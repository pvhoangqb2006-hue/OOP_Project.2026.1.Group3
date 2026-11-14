package group3.application.order;

import group3.application.port.payment.PaymentGateway;
import group3.application.port.payment.PaymentLookup;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentStatus;
import group3.domain.refund.RefundRequest;
import group3.shared.validation.Guard;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Đối soát các lần thu/hoàn tiền mà cổng thanh toán chưa trả kết quả rõ ràng. Sau thời gian chờ, tra cứu theo
 * đúng khóa chống trùng đã dùng: thành công thì hoàn tất đơn, bị từ chối hoặc không có giao dịch thì trả trạng
 * thái cũ, chưa rõ thì giữ nguyên để lần sau kiểm tra lại.
 */
public final class PaymentReconciliationService {
  // Thời gian chờ mặc định trước khi tra cứu, dài hơn thời gian chờ của một lần gọi cổng thanh toán.
  public static final Duration DEFAULT_GRACE_PERIOD = Duration.ofMinutes(2);

  /**
   * Số đơn theo từng kết quả của một lượt đối soát.
   *
   * @param checked Số đơn đã tra cứu.
   * @param confirmed Số đơn thu tiền thành công và được xác nhận.
   * @param failed Số đơn thu tiền thất bại và đã trả hàng.
   * @param refunded Số đơn hoàn tiền thành công.
   * @param restored Số đơn hoàn tiền bị từ chối, trở lại trạng thái đã trả.
   * @param unresolved Số đơn vẫn chưa xác định được kết quả.
   */
  public record ReconciliationReport(
      int checked, int confirmed, int failed, int refunded, int restored, int unresolved) {}

  /**
   * Loại thao tác đang chờ kết quả.
   */
  private enum Kind {
    CHARGE,
    CANCEL,
    REFUND
  }

  /**
   * Thông tin cần tra cứu, được chốt trong giao dịch đọc.
   *
   * @param orderId ID đơn hàng.
   * @param key Khóa chống trùng đã gửi cho cổng thanh toán.
   * @param kind Loại thao tác.
   * @param refundId ID yêu cầu hoàn tiền khi kind là REFUND.
   */
  private record Check(String orderId, String key, Kind kind, String refundId) {}

  /**
   * Kết quả áp dụng cho một đơn.
   */
  private enum Result {
    CONFIRMED,
    FAILED,
    REFUNDED,
    RESTORED,
    UNRESOLVED,
    SKIPPED
  }

  // Repository lưu đơn hàng.
  private final Repository<Order> orders;
  // Repository lưu yêu cầu hoàn tiền.
  private final Repository<RefundRequest> refunds;
  // Cổng thu tiền và hoàn tiền.
  private final PaymentGateway gateway;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;
  // Dùng chung logic cập nhật đơn và biên nhận checkout với lần thu tiền trực tiếp.
  private final OrderService orderService;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;
  // Thời gian chờ trước khi tra cứu một thao tác chưa rõ kết quả.
  private final Duration gracePeriod;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public PaymentReconciliationService(
      Repository<Order> orders,
      Repository<RefundRequest> refunds,
      PaymentGateway gateway,
      UnitOfWork tx,
      AccessPolicy access,
      OrderService orderService,
      Clock clock,
      Duration gracePeriod) {
    this.orders = orders;
    this.refunds = refunds;
    this.gateway = gateway;
    this.tx = tx;
    this.access = access;
    this.orderService = orderService;
    this.clock = clock;
    this.gracePeriod = Guard.notNull(gracePeriod, "Grace period");
  }

  /**
   * Cho quản lý chạy đối soát ngay thay vì chờ lịch chạy định kỳ.
   */
  public ReconciliationReport reconcileNow() {
    tx.read(access::manager);
    return reconcileAll();
  }

  /**
   * Chạy đối soát cho mọi đơn đã chờ quá thời gian quy định; được bộ lập lịch gọi định kỳ.
   */
  public ReconciliationReport reconcileAll() {
    Instant cutoff = clock.instant().minus(gracePeriod);
    List<Check> checks = tx.read(() -> collect(cutoff));
    int confirmed = 0, failed = 0, refunded = 0, restored = 0, unresolved = 0;
    for (Check check : checks) {
      PaymentLookup lookup;
      try {
        // Tra cứu ngoài giao dịch để không giữ khóa dữ liệu trong lúc chờ mạng.
        lookup =
            check.kind() == Kind.CHARGE
                ? gateway.lookupCharge(check.key())
                : gateway.lookupRefund(check.key());
      } catch (RuntimeException e) {
        unresolved++;
        continue;
      }
      PaymentLookup outcome =
          lookup == null ? PaymentLookup.of(PaymentLookup.Outcome.UNKNOWN) : lookup;
      switch (tx.write(() -> apply(check, outcome))) {
        case CONFIRMED -> confirmed++;
        case FAILED -> failed++;
        case REFUNDED -> refunded++;
        case RESTORED -> restored++;
        case UNRESOLVED -> unresolved++;
        case SKIPPED -> {}
      }
    }
    return new ReconciliationReport(
        checks.size(), confirmed, failed, refunded, restored, unresolved);
  }

  /**
   * Chọn đơn đang chờ kết quả và xác định khóa đã dùng; đơn đã giao đang hoàn tiền thuộc luồng duyệt hoàn tiền.
   */
  private List<Check> collect(Instant cutoff) {
    List<Check> checks = new ArrayList<>();
    for (Order order : orders.findAll()) {
      if (!order.isAwaitingProvider(cutoff)) continue;
      if (order.getPayment().getStatus() == PaymentStatus.PROCESSING) {
        checks.add(new Check(order.getId(), order.paymentKey(), Kind.CHARGE, null));
      } else if (order.getStatus() == OrderStatus.DELIVERED) {
        pendingRefund(order)
            .ifPresent(
                r -> checks.add(new Check(order.getId(), "refund:" + r.getId(), Kind.REFUND, r.getId())));
      } else {
        checks.add(new Check(order.getId(), "cancel:" + order.getId(), Kind.CANCEL, null));
      }
    }
    return checks;
  }

  /**
   * Tìm yêu cầu hoàn tiền đang được duyệt của đơn.
   */
  private Optional<RefundRequest> pendingRefund(Order order) {
    return refunds.findAll().stream()
        .filter(r -> r.getOrder().equals(order) && r.isPending() && r.getPendingReviewerId() != null)
        .findFirst();
  }

  /**
   * Áp dụng kết quả tra cứu sau khi kiểm tra đơn vẫn ở đúng trạng thái lúc thu thập.
   */
  private Result apply(Check check, PaymentLookup lookup) {
    Order order = orders.getById(check.orderId());
    PaymentStatus status = order.getPayment().getStatus();
    if (lookup.outcome() == PaymentLookup.Outcome.UNKNOWN) return Result.UNRESOLVED;
    boolean succeeded = lookup.outcome() == PaymentLookup.Outcome.SUCCEEDED;
    if (check.kind() == Kind.CHARGE) {
      if (status != PaymentStatus.PROCESSING || !order.paymentKey().equals(check.key()))
        return Result.SKIPPED;
      orderService.applyChargeResult(order, lookup.transactionId(), succeeded);
      return succeeded ? Result.CONFIRMED : Result.FAILED;
    }
    if (status != PaymentStatus.REFUNDING) return Result.SKIPPED;
    RefundRequest request = check.refundId() == null ? null : refunds.getById(check.refundId());
    if (succeeded) {
      order.getPayment().markRefunded();
      if (request == null) order.cancel();
      else {
        order.refund();
        request.completeApproval();
        refunds.save(request);
      }
      orders.save(order);
      return Result.REFUNDED;
    }
    order.reversalFailed();
    orders.save(order);
    if (request != null) {
      request.cancelApproval();
      refunds.save(request);
    }
    return Result.RESTORED;
  }
}

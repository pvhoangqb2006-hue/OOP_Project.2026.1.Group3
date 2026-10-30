package group3.application.order;

import group3.application.idempotency.IdempotencyService;
import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.shipping.ShippingProvider;
import group3.application.security.AccessPolicy;
import group3.domain.account.Address;
import group3.domain.account.Customer;
import group3.domain.cart.PriceQuote;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.domain.order.Shipment;
import group3.domain.promotion.Voucher;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.PaymentDeclinedException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;

/**
 * Điều phối đặt hàng, thanh toán, hủy và giao hàng. Ghi trạng thái trong giao dịch, gọi nhà cung cấp bên
 * ngoài rồi ghi nhận kết quả để kiểm soát thao tác đồng thời.
 */
public final class OrderService {
  // Repository lưu đơn hàng.
  private final Repository<Order> orders;
  // Repository lưu mã giảm giá.
  private final Repository<Voucher> vouchers;
  // Repository lưu báo giá giỏ hàng.
  private final Repository<PriceQuote> quotes;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;
  // Dịch vụ chống thực thi yêu cầu trùng.
  private final IdempotencyService idempotency;
  // Cổng thu tiền và hoàn tiền.
  private final PaymentGateway gateway;
  // Nhà cung cấp tạo vận đơn.
  private final ShippingProvider shipping;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public OrderService(
      Repository<Order> orders,
      Repository<Voucher> vouchers,
      Repository<PriceQuote> quotes,
      UnitOfWork tx,
      AccessPolicy access,
      IdempotencyService idempotency,
      PaymentGateway gateway,
      ShippingProvider shipping,
      Clock clock) {
    this.orders = orders;
    this.vouchers = vouchers;
    this.quotes = quotes;
    this.tx = tx;
    this.access = access;
    this.idempotency = idempotency;
    this.gateway = gateway;
    this.shipping = shipping;
    this.clock = clock;
  }

  /**
   * Xác minh báo giá và chống tạo đơn trùng; COD giữ hàng/xác nhận ngay, trả trước đi qua processPayment().
   */
  public Order placeOrder(
      String quoteToken,
      long revision,
      Address address,
      PaymentMethod method,
      String voucherCode,
      String key) {
    Guard.notBlank(quoteToken, "Quote token");
    Guard.notNull(address, "Address");
    Guard.notNull(method, "Payment method");
    if (revision < 0) throw new group3.shared.exception.ValidationException("INVALID_REVISION");
    String fingerprint =
        Fingerprint.of(
            quoteToken,
            "" + revision,
            address.receiverName(),
            address.phone(),
            address.street(),
            address.city(),
            method.name(),
            voucherCode);
    IdempotencyService.Outcome<Order> result =
        tx.write(
            () -> {
              Customer customer = access.customer();
              return idempotency.executeOutcome(
                  customer.getId(),
                  "order.create",
                  key,
                  fingerprint,
                  () -> {
                    PriceQuote quote = quotes.getById(quoteToken);
                    quote.verify(customer, revision, clock.instant());
                    Voucher voucher =
                        voucherCode == null || voucherCode.isBlank()
                            ? null
                            : findVoucher(voucherCode);
                    Order order =
                        Order.prepare(
                            customer,
                            address,
                            method,
                            voucher,
                            clock.instant(),
                            quote.getExpiresAt());
                    if (!method.isOnline()) {
                      order.reserve(clock.instant());
                      order.confirm();
                    }
                    orders.insert(order);
                    return order;
                  });
            });
    // Yêu cầu trùng nhận kết quả đã lưu; thanh toán còn dang dở trả xung đột để tránh thu lặp.
    if (result.replay()) {
      if (method.isOnline()
          && (result.value().getPayment().getStatus() == PaymentStatus.UNPAID
              || result.value().getPayment().getStatus() == PaymentStatus.PROCESSING))
        throw new ConflictException("OPERATION_IN_PROGRESS");
      return result.value();
    }
    if (method.isOnline()) {
      processPayment(result.value().getId());
      return tx.write(
          () -> {
            Order current = orders.getById(result.value().getId());
            idempotency.complete(current.getCustomer().getId(), "order.create", key, current);
            return current;
          });
    }
    return result.value();
  }

  /**
   * Dữ liệu đã chốt để gọi cổng thanh toán ngoài giao dịch lưu trữ.
   *
   * @param orderId ID đơn hàng.
   * @param amount Số tiền thập phân chính xác.
   * @param method Phương thức thanh toán.
   * @param key Khóa chống thu tiền trùng.
   */
  private record PaymentCommand(String orderId, Money amount, PaymentMethod method, String key) {}

  /**
   * Ghi trạng thái đang trả và giữ hàng, thu tiền ngoài giao dịch, sau đó xác nhận hoặc giải phóng hàng khi
   * bị từ chối chắc chắn.
   */
  public boolean processPayment(String id) {
    PaymentCommand command =
        tx.write(
            () -> {
              Order order = own(id);
              if (order.getPayment().isPaid()) return null;
              if (!order.getPayment().getMethod().isOnline())
                throw new BusinessRuleException("ONLINE_PAYMENT_REQUIRED");
              order.beginPayment(clock.instant());
              orders.save(order);
              return new PaymentCommand(
                  id,
                  order.getTotal(),
                  order.getPayment().getMethod(),
                  "order:" + id + ":payment:" + order.getPayment().getAttempt());
            });
    if (command == null) return true;
    String transactionId;
    try {
      // Gọi nhà cung cấp sau khi giao dịch giữ hàng đã commit để không giữ khóa trong lúc chờ mạng.
      transactionId = gateway.charge(command.amount(), command.method(), command.key());
    } catch (PaymentDeclinedException decline) {
      tx.run(
          () -> {
            Order order = orders.getById(id);
            order.paymentFailed();
            orders.save(order);
          });
      return false;
    }
    // Kết quả chưa xác định giữ PROCESSING; không tự trả hàng hay thu lại với khóa mới.
    // Chỉ khi có mã giao dịch thành công mới xác nhận đơn trong giao dịch tiếp theo.
    tx.run(
        () -> {
          Order order = orders.getById(id);
          order.getPayment().markPaid(transactionId);
          order.confirm();
          orders.save(order);
        });
    return true;
  }

  /**
   * Lấy các đơn của khách hàng hiện tại theo thứ tự mới nhất.
   */
  public List<Order> viewOrders() {
    return tx.read(
        () -> {
          Customer customer = access.customer();
          return orders.findAll().stream()
              .filter(o -> o.belongsTo(customer))
              .sorted(newestFirst())
              .toList();
        });
  }

  /**
   * Lấy chi tiết sau khi kiểm tra chủ sở hữu đơn.
   */
  public Order viewOrderDetails(String id) {
    return tx.read(() -> own(id));
  }

  /**
   * Cho nhân viên xem mọi đơn theo thứ tự mới nhất.
   */
  public List<Order> viewAllOrders() {
    return tx.read(
        () -> {
          access.staff();
          return orders.findAll().stream().sorted(newestFirst()).toList();
        });
  }

  /**
   * Hủy đơn thuộc khách hàng hiện tại; hoàn khoản đã trả trước khi chốt hủy và trả hàng về kho.
   */
  public void cancelOrder(String id) {
    /**
     * Mã giao dịch và số tiền cần hoàn trước khi hủy đơn.
     *
     * @param transaction Mã giao dịch gốc cần hoàn.
     * @param amount Số tiền thập phân chính xác.
     */
    record Reversal(String transaction, Money amount) {}
    Reversal reversal =
        tx.write(
            () -> {
              Order order = own(id);
              if (order.getStatus() == OrderStatus.CANCELLED) return null;
              if (!order.canCancel()) throw new ConflictException("INVALID_ORDER_STATE");
              if (order.getPayment().isPaid()) {
                order.beginReversal();
                orders.save(order);
                return new Reversal(order.getPayment().getTransactionId(), order.getTotal());
              }
              order.cancel();
              orders.save(order);
              return null;
            });
    if (reversal == null) return;
    try {
      // Khóa gắn với ID đơn giúp nhà cung cấp nhận diện các lần hoàn tiền hủy bị gửi lại.
      gateway.refund(reversal.transaction(), reversal.amount(), "cancel:" + id);
    } catch (PaymentDeclinedException e) {
      tx.run(
          () -> {
            Order o = orders.getById(id);
            o.reversalFailed();
            orders.save(o);
          });
      throw e;
    }
    tx.run(
        () -> {
          Order order = orders.getById(id);
          order.getPayment().markRefunded();
          order.cancel();
          orders.save(order);
        });
  }

  /**
   * Cho nhân viên xác nhận đã giao; các thay đổi khác phải dùng hành động chuyên biệt.
   */
  public void updateOrderStatus(String id, OrderStatus status) {
    tx.run(
        () -> {
          access.staff();
          Order order = orders.getById(id);
          switch (status) {
            case DELIVERED -> order.deliver();
            default -> throw new BusinessRuleException("USE_DEDICATED_ORDER_ACTION");
          }
          orders.save(order);
        });
  }

  /**
   * Đánh dấu đang tạo vận đơn, gọi nhà vận chuyển ngoài giao dịch rồi gắn vận đơn; bỏ cờ nếu tạo thất bại.
   */
  public Shipment createShipment(String id) {
    Order snapshot =
        tx.write(
            () -> {
              access.staff();
              Order order = orders.getById(id);
              order.beginShipping();
              orders.save(order);
              return order;
            });
    Shipment shipment;
    try {
      shipment = shipping.createShipment(snapshot);
    } catch (RuntimeException e) {
      tx.run(() -> orders.getById(id).shippingFailed());
      throw e;
    }
    tx.run(
        () -> {
          Order order = orders.getById(id);
          order.ship(shipment);
          orders.save(order);
        });
    return shipment;
  }

  /**
   * Lấy đơn của khách hàng hiện tại; trả lỗi không tìm thấy nếu đơn thuộc người khác.
   */
  private Order own(String id) {
    Customer customer = access.customer();
    Order order = orders.getById(id);
    if (!order.belongsTo(customer)) throw new NotFoundException("RESOURCE_NOT_FOUND");
    return order;
  }

  /**
   * Tìm mã voucher không phân biệt hoa/thường sau khi kiểm tra không rỗng.
   */
  private Voucher findVoucher(String code) {
    return vouchers.findAll().stream()
        .filter(v -> v.getCode().equalsIgnoreCase(Guard.notBlank(code, "Voucher")))
        .findFirst()
        .orElseThrow(() -> new NotFoundException("VOUCHER_NOT_FOUND"));
  }

  /**
   * Sắp đơn mới nhất trước, dùng ID để ổn định thứ tự nếu trùng thời điểm.
   */
  private static Comparator<Order> newestFirst() {
    return Comparator.comparing(Order::getCreatedAt).reversed().thenComparing(Order::getId);
  }
}

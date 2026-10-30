package group3.application.refund;

import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Customer;
import group3.domain.account.Manager;
import group3.domain.approval.RequestStatus;
import group3.domain.order.Order;
import group3.domain.order.PaymentStatus;
import group3.domain.refund.RefundRequest;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.PaymentDeclinedException;
import group3.shared.money.Money;
import java.util.List;

/**
 * Điều phối khách hàng gửi yêu cầu hoàn tiền và quản lý xử lý yêu cầu. Hoàn tiền trực tuyến được gọi ngoài
 * giao dịch lưu trữ, với khóa chống hoàn trùng.
 */
public final class RefundService {
  // Repository lưu yêu cầu hoàn tiền.
  private final Repository<RefundRequest> refunds;
  // Repository lưu đơn hàng.
  private final Repository<Order> orders;
  // Cổng thu tiền và hoàn tiền.
  private final PaymentGateway gateway;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public RefundService(
      Repository<RefundRequest> refunds,
      Repository<Order> orders,
      PaymentGateway gateway,
      UnitOfWork tx,
      AccessPolicy access) {
    this.refunds = refunds;
    this.orders = orders;
    this.gateway = gateway;
    this.tx = tx;
    this.access = access;
  }

  /**
   * Tạo yêu cầu cho đơn đã giao của chính khách hàng, ngăn yêu cầu trùng chưa bị từ chối.
   */
  public RefundRequest requestRefund(String orderId, String reason) {
    return tx.write(
        () -> {
          Customer customer = access.customer();
          Order order = orders.getById(orderId);
          if (!order.belongsTo(customer)) throw new NotFoundException("RESOURCE_NOT_FOUND");
          if (refunds.findAll().stream()
              .anyMatch(r -> r.getOrder().equals(order) && r.getStatus() != RequestStatus.REJECTED))
            throw new ConflictException("REFUND_EXISTS");
          RefundRequest request = new RefundRequest(order, reason);
          refunds.insert(request);
          return request;
        });
  }

  /**
   * Cho quản lý xem toàn bộ yêu cầu hoàn tiền.
   */
  public List<RefundRequest> viewRefundRequests() {
    return tx.read(
        () -> {
          access.manager();
          return refunds.findAll();
        });
  }

  /**
   * Khóa luồng hoàn tiền, gọi cổng nếu trả trực tuyến rồi ghi đã hoàn, trả hàng và duyệt yêu cầu.
   */
  public void approveRefund(String id, String note) {
    /**
     * Dữ liệu hoàn tiền cùng người duyệt, chuyển qua ranh giới giao dịch.
     *
     * @param orderId ID đơn hàng.
     * @param transaction Mã giao dịch gốc cần hoàn.
     * @param amount Số tiền thập phân chính xác.
     * @param online Có cần gọi cổng hoàn tiền trực tuyến hay không.
     * @param reviewer ID quản lý phê duyệt.
     */
    record Command(
        String orderId, String transaction, Money amount, boolean online, String reviewer) {}
    Command command =
        tx.write(
            () -> {
              Manager manager = access.manager();
              RefundRequest request = refunds.getById(id);
              if (!request.isPending()) throw new ConflictException("REFUND_ALREADY_PROCESSED");
              Order order = request.getOrder();
              order.beginReversal();
              orders.save(order);
              return new Command(
                  order.getId(),
                  order.getPayment().getTransactionId(),
                  order.getTotal(),
                  order.getPayment().getMethod().isOnline(),
                  manager.getId());
            });
    // Hoàn trực tuyến ngoài giao dịch; COD được ghi nhận hoàn nội bộ trong mô hình demo.
    try {
      if (command.online()) gateway.refund(command.transaction(), command.amount(), "refund:" + id);
    } catch (PaymentDeclinedException e) {
      // Chỉ mở lại trạng thái khi chắc chắn nhà cung cấp chưa thực hiện hoàn tiền.
      tx.run(() -> orders.getById(command.orderId()).reversalFailed());
      throw e;
    }
    tx.run(
        () -> {
          RefundRequest request = refunds.getById(id);
          Order order = orders.getById(command.orderId());
          order.getPayment().markRefunded();
          order.refund();
          request.approveById(command.reviewer(), note);
          orders.save(order);
          refunds.save(request);
        });
  }

  /**
   * Cho quản lý từ chối kèm lý do, chặn từ chối khi hoàn tiền đang thực hiện.
   */
  public void rejectRefund(String id, String reason) {
    tx.run(
        () -> {
          Manager manager = access.manager();
          RefundRequest request = refunds.getById(id);
          if (request.getOrder().getPayment().getStatus() == PaymentStatus.REFUNDING)
            throw new ConflictException("OPERATION_IN_PROGRESS");
          request.reject(manager, reason);
          refunds.save(request);
        });
  }
}

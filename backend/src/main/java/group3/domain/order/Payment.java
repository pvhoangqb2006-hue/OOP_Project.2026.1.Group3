package group3.domain.order;

import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;

/**
 * Quản lý phương thức, số tiền, mã giao dịch và trạng thái thanh toán/hoàn tiền. Mỗi lần bắt đầu thanh toán
 * tăng số lần thử để tạo khóa giao dịch.
 */
public final class Payment implements java.io.Serializable {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Phương thức thanh toán của đơn.
  private final PaymentMethod method;
  // Số tiền thanh toán hoặc mức giảm cố định.
  private final Money amount;
  // Trạng thái hiện tại của đối tượng.
  private PaymentStatus status = PaymentStatus.UNPAID;
  // Mã giao dịch do cổng thanh toán hoặc luồng COD cấp.
  private String transactionId;
  // Số lần bắt đầu thanh toán để tạo khóa riêng cho từng lần thử.
  private int attempt;

  /**
   * Trả số lần bắt đầu thanh toán.
   */
  public int getAttempt() {
    return attempt;
  }

  /**
   * Khởi tạo khoản thanh toán theo phương thức hợp lệ và số tiền đã chốt.
   */
  Payment(PaymentMethod method, Money amount) {
    this.method = Guard.notNull(method, "Method");
    this.amount = amount;
  }

  /**
   * Cho phép bắt đầu từ chưa trả hoặc thất bại; chuyển sang PROCESSING và tăng lần thử.
   */
  public void begin() {
    if (status != PaymentStatus.UNPAID && status != PaymentStatus.FAILED)
      throw new ConflictException("PAYMENT_IN_PROGRESS");
    status = PaymentStatus.PROCESSING;
    attempt++;
  }

  /**
   * Kiểm tra trạng thái hợp lệ theo trả trước/COD, lưu mã giao dịch và đánh dấu đã trả.
   */
  public void markPaid(String id) {
    if (method.isOnline() && status != PaymentStatus.PROCESSING
        || !method.isOnline() && status != PaymentStatus.UNPAID)
      throw new ConflictException("INVALID_PAYMENT_STATE");
    transactionId = Guard.notBlank(id, "Transaction ID");
    status = PaymentStatus.PAID;
  }

  /**
   * Chỉ đánh dấu thất bại khi một lần thanh toán đang xử lý.
   */
  public void markFailed() {
    if (status != PaymentStatus.PROCESSING) throw new ConflictException("INVALID_PAYMENT_STATE");
    status = PaymentStatus.FAILED;
  }

  /**
   * Chỉ bắt đầu hoàn tiền khi thanh toán đã thành công.
   */
  public void beginRefund() {
    if (status != PaymentStatus.PAID) throw new ConflictException("INVALID_PAYMENT_STATE");
    status = PaymentStatus.REFUNDING;
  }

  /**
   * Đưa lần hoàn tiền bị từ chối trở lại trạng thái đã trả.
   */
  public void refundFailed() {
    if (status != PaymentStatus.REFUNDING) throw new ConflictException("INVALID_PAYMENT_STATE");
    status = PaymentStatus.PAID;
  }

  /**
   * Chỉ xác nhận đã hoàn khi đang trong quy trình hoàn tiền.
   */
  public void markRefunded() {
    if (status != PaymentStatus.REFUNDING) throw new ConflictException("INVALID_PAYMENT_STATE");
    status = PaymentStatus.REFUNDED;
  }

  /**
   * Kiểm tra thanh toán đã ở trạng thái PAID.
   */
  public boolean isPaid() {
    return status == PaymentStatus.PAID;
  }

  /**
   * Trả phương thức thanh toán.
   */
  public PaymentMethod getMethod() {
    return method;
  }

  /**
   * Trả số tiền thanh toán.
   */
  public Money getAmount() {
    return amount;
  }

  /**
   * Trả trạng thái hiện tại.
   */
  public PaymentStatus getStatus() {
    return status;
  }

  /**
   * Trả mã giao dịch, có thể null trước khi trả tiền.
   */
  public String getTransactionId() {
    return transactionId;
  }
}

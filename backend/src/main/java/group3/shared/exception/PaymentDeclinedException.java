package group3.shared.exception;

/**
 * Báo nhà cung cấp từ chối chắc chắn và chưa phát sinh tác động tài chính. Không dùng cho trường hợp kết quả
 * thanh toán/hoàn tiền chưa xác định.
 */
public final class PaymentDeclinedException extends BusinessRuleException {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Truyền thông báo hoặc mã lỗi lên lớp ngoại lệ cha.
   */
  public PaymentDeclinedException(String message) {
    super(message);
  }
}

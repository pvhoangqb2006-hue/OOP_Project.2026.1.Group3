package group3.shared.exception;

/**
 * Báo xung đột với trạng thái hiện tại, phiên bản dữ liệu hoặc khóa chống xử lý trùng.
 */
public class ConflictException extends BusinessRuleException {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Truyền thông báo hoặc mã lỗi lên lớp ngoại lệ cha.
   */
  public ConflictException(String code) {
    super(code);
  }
}

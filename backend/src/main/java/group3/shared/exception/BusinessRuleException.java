package group3.shared.exception;

/**
 * Báo thao tác vi phạm quy tắc nghiệp vụ dù dữ liệu có thể đúng định dạng.
 */
public class BusinessRuleException extends AppException {

  // Phiên bản tuần tự hóa của lớp ngoại lệ.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Truyền thông báo hoặc mã lỗi lên lớp ngoại lệ cha.
   */
  public BusinessRuleException(String message) {
    super(message);
  }
}

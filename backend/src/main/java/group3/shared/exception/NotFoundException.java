package group3.shared.exception;

/**
 * Báo tài nguyên không tồn tại hoặc không được công khai cho người yêu cầu.
 */
public class NotFoundException extends AppException {

  // Phiên bản tuần tự hóa của lớp ngoại lệ.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Truyền thông báo hoặc mã lỗi lên lớp ngoại lệ cha.
   */
  public NotFoundException(String message) {
    super(message);
  }
}

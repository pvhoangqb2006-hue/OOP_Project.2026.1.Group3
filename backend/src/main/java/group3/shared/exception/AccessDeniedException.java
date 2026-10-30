package group3.shared.exception;

/**
 * Báo lỗi thiếu xác thực, tài khoản không hoạt động hoặc không đủ quyền thực hiện thao tác.
 */
public class AccessDeniedException extends AppException {

  // Phiên bản tuần tự hóa của lớp ngoại lệ.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Truyền thông báo hoặc mã lỗi lên lớp ngoại lệ cha.
   */
  public AccessDeniedException(String message) {
    super(message);
  }
}

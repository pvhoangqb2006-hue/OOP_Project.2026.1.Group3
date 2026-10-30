package group3.shared.exception;

/**
 * Báo dữ liệu đầu vào thiếu, sai định dạng hoặc ngoài miền giá trị cho phép.
 */
public class ValidationException extends AppException {

  // Phiên bản tuần tự hóa của lớp ngoại lệ.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Truyền thông báo hoặc mã lỗi lên lớp ngoại lệ cha.
   */
  public ValidationException(String message) {
    super(message);
  }
}

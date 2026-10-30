package group3.shared.exception;

/**
 * Ngoại lệ gốc của ứng dụng, kế thừa RuntimeException để có thể truyền lỗi nghiệp vụ đến bộ xử lý API.
 */
public class AppException extends RuntimeException {

  // Phiên bản tuần tự hóa của lớp ngoại lệ.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Truyền thông báo hoặc mã lỗi lên lớp ngoại lệ cha.
   */
  public AppException(String message) {
    super(message);
  }
}

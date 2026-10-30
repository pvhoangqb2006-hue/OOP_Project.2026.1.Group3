package group3.application.port.security;

/**
 * Cung cấp ID từ bộ xác thực đáng tin cậy; không lấy danh tính người thao tác từ các trường do client gửi
 * lên.
 */
public interface CurrentIdentity {
  /**
   * Trả ID người đã xác thực hoặc null nếu chưa có danh tính hợp lệ.
   */
  String userId();
}

package group3.application.port.security;

/**
 * Hợp đồng băm và đối chiếu mật khẩu, giúp tầng ứng dụng không phụ thuộc thư viện bảo mật cụ thể.
 */
public interface CredentialHasher {
  /**
   * Băm mật khẩu rõ để lưu trữ.
   */
  String encode(String password);

  /**
   * Đối chiếu mật khẩu rõ với chuỗi đã băm.
   */
  boolean matches(String password, String encoded);
}

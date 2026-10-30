package group3.infrastructure.security;

import group3.application.port.security.CredentialHasher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Adapter chuyển hợp đồng CredentialHasher sang PasswordEncoder của Spring Security.
 */
@Component
public final class SpringCredentialHasher implements CredentialHasher {
  // Bộ mã hóa mật khẩu do Spring cấu hình.
  private final PasswordEncoder encoder;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public SpringCredentialHasher(PasswordEncoder encoder) {
    this.encoder = encoder;
  }

  /**
   * Ủy quyền băm mật khẩu cho PasswordEncoder đã cấu hình.
   */  @Override

  public String encode(String value) {
    return encoder.encode(value);
  }

  /**
   * Từ chối giá trị null, sau đó dùng PasswordEncoder đối chiếu mật khẩu.
   */  @Override

  public boolean matches(String value, String encoded) {
    return value != null && encoder.matches(value, encoded);
  }
}

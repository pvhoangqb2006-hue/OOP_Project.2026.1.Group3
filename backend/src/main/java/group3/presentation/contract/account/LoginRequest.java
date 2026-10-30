package group3.presentation.contract.account;

/**
 * Dữ liệu JSON đăng nhập gồm email và mật khẩu; xác thực do AccountController và Spring Security thực hiện.
 *
 * @param email Email tài khoản.
 * @param password Mật khẩu rõ đầu vào, được xử lý tại tầng xác thực/dịch vụ.
 */
public record LoginRequest(String email, String password) {}

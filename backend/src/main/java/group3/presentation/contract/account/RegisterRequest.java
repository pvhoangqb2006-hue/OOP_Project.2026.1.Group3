package group3.presentation.contract.account;

/**
 * Dữ liệu JSON đăng ký khách hàng gồm thông tin liên hệ và mật khẩu; AccountService kiểm tra và băm mật khẩu.
 *
 * @param email Email tài khoản.
 * @param password Mật khẩu rõ đầu vào, được xử lý tại tầng xác thực/dịch vụ.
 * @param fullName Họ tên người dùng.
 * @param phone Số điện thoại liên hệ.
 */
public record RegisterRequest(String email, String password, String fullName, String phone) {}

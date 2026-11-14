package group3.presentation.contract.account;

/**
 * Dữ liệu JSON quản lý tạo tài khoản nhân viên.
 *
 * @param email Email đăng nhập.
 * @param password Mật khẩu ban đầu, được băm trước khi lưu.
 * @param fullName Họ tên.
 * @param phone Số điện thoại.
 * @param position Chức vụ.
 */
public record CreateStaffRequest(
    String email, String password, String fullName, String phone, String position) {}

package group3.presentation.contract.account;

/**
 * Dữ liệu JSON quản lý sửa hồ sơ và chức vụ của nhân viên.
 *
 * @param fullName Họ tên mới.
 * @param phone Số điện thoại mới.
 * @param position Chức vụ mới.
 */
public record UpdateStaffRequest(String fullName, String phone, String position) {}

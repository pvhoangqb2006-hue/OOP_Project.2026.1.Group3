package group3.presentation.contract.account;

/**
 * Dữ liệu JSON đổi mật khẩu của người dùng hiện tại; mật khẩu cũ được đối chiếu trước khi lưu mật khẩu mới.
 *
 * @param oldPassword Mật khẩu đang dùng.
 * @param newPassword Mật khẩu mới, tối thiểu 6 ký tự.
 */
public record ChangePasswordRequest(String oldPassword, String newPassword) {}

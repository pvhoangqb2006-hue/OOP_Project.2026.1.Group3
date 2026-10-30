package group3.presentation.contract.account;

/**
 * Dữ liệu JSON cập nhật họ tên và số điện thoại của người dùng hiện tại.
 *
 * @param fullName Họ tên người dùng.
 * @param phone Số điện thoại liên hệ.
 */
public record UpdateProfileRequest(String fullName, String phone) {}

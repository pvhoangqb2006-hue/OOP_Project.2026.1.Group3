package group3.presentation.contract.account;

import group3.domain.account.AccountStatus;
import group3.domain.account.Role;
import group3.domain.account.Staff;

/**
 * Dữ liệu tài khoản nhân viên trả qua API quản trị, gồm chức vụ; không chứa mật khẩu đã băm.
 *
 * @param userId ID tài khoản.
 * @param email Email tài khoản.
 * @param fullName Họ tên người dùng.
 * @param phone Số điện thoại liên hệ.
 * @param role Vai trò tài khoản.
 * @param status Trạng thái hiện tại.
 * @param position Chức vụ.
 */
public record StaffResponse(
    String userId,
    String email,
    String fullName,
    String phone,
    Role role,
    AccountStatus status,
    String position) {
  /**
   * Chuyển tài khoản nhân viên sang DTO công khai.
   */
  public static StaffResponse of(Staff s) {
    return new StaffResponse(
        s.getId(), s.getEmail(), s.getFullName(), s.getPhone(), s.getRole(), s.getStatus(), s.getPosition());
  }
}

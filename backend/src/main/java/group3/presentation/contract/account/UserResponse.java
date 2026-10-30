package group3.presentation.contract.account;

import group3.domain.account.AccountStatus;
import group3.domain.account.Role;
import group3.domain.account.User;

/**
 * Dữ liệu tài khoản trả qua API, gồm ID, thông tin liên hệ, vai trò và trạng thái; không chứa mật khẩu đã
 * băm.
 *
 * @param userId ID tài khoản.
 * @param email Email tài khoản.
 * @param fullName Họ tên người dùng.
 * @param phone Số điện thoại liên hệ.
 * @param role Vai trò tài khoản.
 * @param status Trạng thái hiện tại.
 */
public record UserResponse(
    String userId, String email, String fullName, String phone, Role role, AccountStatus status) {
  /**
   * Chuyển tài khoản nghiệp vụ sang DTO công khai, loại thông tin mật khẩu.
   */
  public static UserResponse of(User u) {
    return new UserResponse(
        u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(), u.getStatus());
  }
}

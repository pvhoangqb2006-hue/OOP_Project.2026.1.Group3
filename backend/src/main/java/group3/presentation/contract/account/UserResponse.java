package group3.presentation.contract.account;

import group3.domain.account.AccountStatus;
import group3.domain.account.Role;
import group3.domain.account.User;

public record UserResponse(
    String userId, String email, String fullName, String phone, Role role, AccountStatus status) {
  public static UserResponse of(User u) {
    return new UserResponse(
        u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(), u.getStatus());
  }
}

package group3.frontend.api.dto;

import java.util.Locale;

public final class AuthDtos {
  private AuthDtos() {}

  public record SessionResponse(
      String sessionId, String csrfToken, boolean authenticated, String profileId) {}

  public record User(
      String userId,
      String email,
      String fullName,
      String phone,
      String role,
      String status) {
    public boolean isStaffOrManager() {
      return isStaff() || isManager();
    }

    public boolean isStaff() {
      return "STAFF".equalsIgnoreCase(role);
    }

    public boolean isManager() {
      return "MANAGER".equalsIgnoreCase(role);
    }

    public String displayRole() {
      if (role == null || role.isBlank()) {
        return "Customer";
      }
      String lower = role.toLowerCase(Locale.ROOT);
      return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
  }

  public record RegisterRequest(String email, String password, String fullName, String phone) {}

  public record LoginRequest(String email, String password) {}

  public record LoginResponse(User user, String csrfToken) {}

  public record LogoutResponse(boolean authenticated, String csrfToken, String sessionId) {}

  public record UpdateProfileRequest(String fullName, String phone) {}

  public record ChangePasswordRequest(String oldPassword, String newPassword) {}
}

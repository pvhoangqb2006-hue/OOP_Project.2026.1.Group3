package group3.frontend.api;

import group3.frontend.api.dto.AuthDtos.ChangePasswordRequest;
import group3.frontend.api.dto.AuthDtos.LoginRequest;
import group3.frontend.api.dto.AuthDtos.LoginResponse;
import group3.frontend.api.dto.AuthDtos.LogoutResponse;
import group3.frontend.api.dto.AuthDtos.RegisterRequest;
import group3.frontend.api.dto.AuthDtos.SessionResponse;
import group3.frontend.api.dto.AuthDtos.UpdateProfileRequest;
import group3.frontend.api.dto.AuthDtos.User;
import java.io.IOException;
import java.util.Objects;

public final class AuthApi {
  private final ApiClient client;

  public AuthApi(ApiClient client) {
    this.client = Objects.requireNonNull(client, "client");
  }

  public SessionResponse bootstrapSession() throws IOException, InterruptedException {
    SessionResponse session = client.postWithoutCsrf("session", null, SessionResponse.class);
    client.updateCsrfToken(session.csrfToken());
    return session;
  }

  public User register(String email, String password, String fullName, String phone)
      throws IOException, InterruptedException {
    RegisterRequest payload = new RegisterRequest(email, password, fullName, phone);
    return client.post("auth/register", payload, User.class);
  }

  public LoginResponse login(String email, String password)
      throws IOException, InterruptedException {
    LoginResponse response = client.post("auth/login", new LoginRequest(email, password), LoginResponse.class);
    client.updateCsrfToken(response.csrfToken());
    return response;
  }

  public LogoutResponse logout() throws IOException, InterruptedException {
    LogoutResponse response = client.post("auth/logout", null, LogoutResponse.class);
    client.updateCsrfToken(response.csrfToken());
    return response;
  }

  public SessionResponse logoutAndStartGuestSession() throws IOException, InterruptedException {
    logout();
    return bootstrapSession();
  }

  public User getMyProfile() throws IOException, InterruptedException {
    return client.get("users/me", User.class);
  }

  public User updateMyProfile(String fullName, String phone)
      throws IOException, InterruptedException {
    return client.patch("users/me", new UpdateProfileRequest(fullName, phone), User.class);
  }

  public void changePassword(String oldPassword, String newPassword)
      throws IOException, InterruptedException {
    client.postNoContent("users/me/password", new ChangePasswordRequest(oldPassword, newPassword));
  }
}

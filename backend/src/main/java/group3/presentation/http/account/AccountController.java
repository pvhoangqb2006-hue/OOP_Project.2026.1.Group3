package group3.presentation.http.account;

import group3.application.account.AccountService;
import group3.presentation.contract.account.ChangePasswordRequest;
import group3.presentation.contract.account.LoginRequest;
import group3.presentation.contract.account.RegisterRequest;
import group3.presentation.contract.account.UpdateProfileRequest;
import group3.presentation.contract.account.UserResponse;
import group3.presentation.session.ShopperHttpSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API cho phiên, hồ sơ ẩn danh, đăng ký, đăng nhập, đăng xuất, hồ sơ cá nhân và đổi mật khẩu. Chuyển dữ
 * liệu HTTP sang dịch vụ và trả DTO không chứa mật khẩu.
 */
@RestController
@RequestMapping("/api/v1")
public final class AccountController {
  // Dịch vụ quản lý tài khoản của người dùng hiện tại.
  private final AccountService accounts;
  private final ShopperHttpSession sessions;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public AccountController(AccountService accounts, ShopperHttpSession sessions) {
    this.accounts = accounts;
    this.sessions = sessions;
  }

  /**
   * Khởi tạo phiên và trả token CSRF cùng trạng thái đăng nhập. Khách
   * chưa đăng nhập được khôi phục hồ sơ ẩn danh từ cookie hoặc nhận hồ sơ mới.
   */
  @PostMapping("/session")
  public Map<String, Object> session(HttpServletRequest request, HttpServletResponse response) {
    var session = sessions.open(request, response);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("session_id", session.sessionId());
    body.put("csrf_token", session.csrfToken());
    body.put("authenticated", session.authenticated());
    if (!session.authenticated()) body.put("profile_id", session.profileId());
    return body;
  }

  /**
   * Nhận JSON đăng ký, gọi dịch vụ tạo khách hàng và trả HTTP 201 kèm hồ sơ công khai.
   */
  @PostMapping("/auth/register")
  public ResponseEntity<UserResponse> register(@RequestBody RegisterRequest input) {
    return ResponseEntity.status(201)
        .body(
            UserResponse.of(
                accounts.register(
                    input.email(), input.password(), input.fullName(), input.phone())));
  }

  /**
   * Xác thực tài khoản, đổi ID phiên, lưu SecurityContext và cấp lại CSRF; gộp giỏ, danh sách yêu thích và
   * hồ sơ hành vi ẩn danh vào tài khoản; chặn đổi sang tài khoản khác khi chưa đăng xuất.
   */
  @PostMapping("/auth/login")
  public Map<String, Object> login(
      @RequestBody LoginRequest input, HttpServletRequest request, HttpServletResponse response) {
    var result = sessions.login(input.email(), input.password(), request, response);
    return Map.of("user", UserResponse.of(result.user()), "csrf_token", result.csrfToken());
  }

  /**
   * Xóa danh tính, phiên cũ và cookie hồ sơ, tạo phiên ẩn danh mới cùng token CSRF mới.
   */
  @PostMapping("/auth/logout")
  public Map<String, Object> logout(HttpServletRequest request, HttpServletResponse response) {
    var session = sessions.logout(request, response);
    return Map.of(
        "authenticated",
        session.authenticated(),
        "csrf_token",
        session.csrfToken(),
        "session_id",
        session.sessionId());
  }

  /**
   * Trả hồ sơ công khai của tài khoản hiện tại.
   */
  @GetMapping("/users/me")
  public UserResponse me() {
    return UserResponse.of(accounts.viewProfile());
  }

  /**
   * Cập nhật họ tên và điện thoại từ JSON rồi trả hồ sơ mới.
   */
  @PatchMapping("/users/me")
  public UserResponse profile(@RequestBody UpdateProfileRequest input) {
    return UserResponse.of(accounts.editProfile(input.fullName(), input.phone()));
  }

  /**
   * Đổi mật khẩu sau khi đối chiếu mật khẩu cũ rồi đổi ID phiên để vô hiệu ID cũ có thể đã bị lộ.
   */
  @PostMapping("/users/me/password")
  public ResponseEntity<Void> changePassword(
      @RequestBody ChangePasswordRequest input, HttpServletRequest request) {
    sessions.changePassword(input.oldPassword(), input.newPassword(), request);
    return ResponseEntity.noContent().build();
  }
}

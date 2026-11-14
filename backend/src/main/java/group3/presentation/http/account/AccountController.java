package group3.presentation.http.account;

import group3.application.account.AccountService;
import group3.application.profile.ProfileService;
import group3.domain.profile.VisitorProfile;
import group3.infrastructure.security.SessionProfile;
import group3.presentation.contract.account.ChangePasswordRequest;
import group3.presentation.contract.account.LoginRequest;
import group3.presentation.contract.account.RegisterRequest;
import group3.presentation.contract.account.UpdateProfileRequest;
import group3.presentation.contract.account.UserResponse;
import group3.shared.exception.ConflictException;
import group3.shared.validation.Guard;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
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
  // Tên cookie chứa token của hồ sơ ẩn danh.
  static final String PROFILE_COOKIE = "profile_token";

  // Dịch vụ quản lý tài khoản của người dùng hiện tại.
  private final AccountService accounts;
  // Dịch vụ hồ sơ ẩn danh và gộp dữ liệu khi đăng nhập.
  private final ProfileService profiles;
  // Bộ xác thực email và mật khẩu.
  private final AuthenticationManager authentication;
  // Bộ lưu ngữ cảnh xác thực trong phiên HTTP.
  private final SecurityContextRepository contexts;
  // Bộ tạo và lưu token chống giả mạo yêu cầu.
  private final HttpSessionCsrfTokenRepository csrf;
  // Có đặt cờ Secure cho cookie hồ sơ hay không, theo cấu hình cookie phiên.
  private final boolean secureCookie;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public AccountController(
      AccountService accounts,
      ProfileService profiles,
      AuthenticationManager authentication,
      SecurityContextRepository contexts,
      HttpSessionCsrfTokenRepository csrf,
      @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookie) {
    this.accounts = accounts;
    this.profiles = profiles;
    this.authentication = authentication;
    this.contexts = contexts;
    this.csrf = csrf;
    this.secureCookie = secureCookie;
  }

  /**
   * Khởi tạo phiên và trả token CSRF cùng trạng thái đăng nhập. Khách
   * chưa đăng nhập được khôi phục hồ sơ ẩn danh từ cookie hoặc nhận hồ sơ mới.
   */
  @PostMapping("/session")
  public Map<String, Object> session(HttpServletRequest request, HttpServletResponse response) {
    request.getSession();
    CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
    boolean authenticated = isAuthenticated();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("session_id", publicSessionId(request));
    body.put("csrf_token", token.getToken());
    body.put("authenticated", authenticated);
    if (!authenticated) body.put("profile_id", bootstrapProfile(request, response));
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
    if (isAuthenticated() && !accounts.viewProfile().getEmail().equals(Guard.email(input.email())))
      throw new ConflictException("ACCOUNT_SWITCH_REQUIRES_LOGOUT");
    var result =
        authentication.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(
                Guard.email(input.email()), input.password()));

    request.getSession();
    // Đổi ID sau đăng nhập để ngăn tái sử dụng ID phiên có trước khi xác thực.
    request.changeSessionId();
    request.getSession().setAttribute("public_session_id", java.util.UUID.randomUUID().toString());
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(result);
    SecurityContextHolder.setContext(context);
    // Lưu xác thực vào phiên cho các yêu cầu sau và đổi token CSRF sau đăng nhập.
    contexts.saveContext(context, request, response);
    CsrfToken token = csrf.generateToken(request);
    csrf.saveToken(token, request, response);
    // Dữ liệu ẩn danh chỉ được gộp sau khi danh tính đã được xác thực và lưu vào phiên.
    HttpSession session = request.getSession();
    if (session.getAttribute(SessionProfile.ATTRIBUTE) instanceof String profileId) {
      profiles.mergeIntoCurrentUser(profileId);
      session.removeAttribute(SessionProfile.ATTRIBUTE);
      expireProfileCookie(response);
    }
    return Map.of("user", UserResponse.of(accounts.viewProfile()), "csrf_token", token.getToken());
  }

  /**
   * Xóa danh tính, phiên cũ và cookie hồ sơ, tạo phiên ẩn danh mới cùng token CSRF mới.
   */
  @PostMapping("/auth/logout")
  public Map<String, Object> logout(HttpServletRequest request, HttpServletResponse response) {
    SecurityContextHolder.clearContext();
    HttpSession old = request.getSession(false);
    if (old != null) old.invalidate();
    request.getSession();
    contexts.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
    CsrfToken token = csrf.generateToken(request);
    csrf.saveToken(token, request, response);
    expireProfileCookie(response);
    return Map.of(
        "authenticated",
        false,
        "csrf_token",
        token.getToken(),
        "session_id",
        publicSessionId(request));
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
    accounts.changePassword(input.oldPassword(), input.newPassword());
    request.changeSessionId();
    return ResponseEntity.noContent().build();
  }

  /**
   * Dùng hồ sơ đang gắn với phiên nếu còn hạn; nếu không thì khôi phục từ cookie hoặc cấp hồ sơ và cookie mới.
   */
  private String bootstrapProfile(HttpServletRequest request, HttpServletResponse response) {
    HttpSession session = request.getSession();
    if (session.getAttribute(SessionProfile.ATTRIBUTE) instanceof String current
        && profiles.isUsable(current)) return current;
    String token = cookie(request, PROFILE_COOKIE);
    Optional<String> resumed = profiles.resumeProfile(token);
    String profileId;
    if (resumed.isPresent()) {
      profileId = resumed.get();
      // Gia hạn cookie cùng với thời hạn hồ sơ vừa được gia hạn.
      writeProfileCookie(response, token, VisitorProfile.LIFETIME);
    } else {
      ProfileService.IssuedProfile issued = profiles.startProfile();
      writeProfileCookie(response, issued.token(), VisitorProfile.LIFETIME);
      profileId = issued.profileId();
    }
    session.setAttribute(SessionProfile.ATTRIBUTE, profileId);
    return profileId;
  }

  /**
   * Đặt cookie hồ sơ HttpOnly, SameSite=Lax với thời hạn cho trước.
   */
  private void writeProfileCookie(HttpServletResponse response, String value, Duration maxAge) {
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        ResponseCookie.from(PROFILE_COOKIE, value)
            .httpOnly(true)
            .secure(secureCookie)
            .sameSite("Lax")
            .path("/")
            .maxAge(maxAge)
            .build()
            .toString());
  }

  /**
   * Xóa cookie hồ sơ khi khách đăng nhập hoặc đăng xuất.
   */
  private void expireProfileCookie(HttpServletResponse response) {
    writeProfileCookie(response, "", Duration.ZERO);
  }

  /**
   * Đọc giá trị cookie theo tên, trả null nếu không có.
   */
  private static String cookie(HttpServletRequest request, String name) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) return null;
    for (Cookie cookie : cookies) if (name.equals(cookie.getName())) return cookie.getValue();
    return null;
  }

  /**
   * Kiểm tra có xác thực hợp lệ và không phải danh tính ẩn danh.
   */
  private boolean isAuthenticated() {
    var a = SecurityContextHolder.getContext().getAuthentication();
    return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
  }

  /**
   * Lấy hoặc tạo UUID công khai của phiên, tách khỏi ID phiên HTTP dùng trong cookie.
   */
  private String publicSessionId(HttpServletRequest request) {
    HttpSession session = request.getSession();
    String id = (String) session.getAttribute("public_session_id");
    if (id == null) {
      id = java.util.UUID.randomUUID().toString();
      session.setAttribute("public_session_id", id);
    }
    return id;
  }
}

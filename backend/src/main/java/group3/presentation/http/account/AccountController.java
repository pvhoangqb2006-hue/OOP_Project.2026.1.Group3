package group3.presentation.http.account;

import group3.application.account.AccountService;
import group3.presentation.contract.account.LoginRequest;
import group3.presentation.contract.account.RegisterRequest;
import group3.presentation.contract.account.UpdateProfileRequest;
import group3.presentation.contract.account.UserResponse;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.validation.Guard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.net.URI;
import java.util.Map;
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
 * REST API cho phiên, đăng ký, đăng nhập, đăng xuất và hồ sơ cá nhân. Chuyển dữ liệu HTTP sang dịch vụ và trả
 * DTO không chứa mật khẩu.
 */
@RestController
@RequestMapping("/api/v1")
public final class AccountController {
  // Dịch vụ quản lý tài khoản của người dùng hiện tại.
  private final AccountService accounts;
  // Bộ xác thực email và mật khẩu.
  private final AuthenticationManager authentication;
  // Bộ lưu ngữ cảnh xác thực trong phiên HTTP.
  private final SecurityContextRepository contexts;
  // Bộ tạo và lưu token chống giả mạo yêu cầu.
  private final HttpSessionCsrfTokenRepository csrf;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public AccountController(
      AccountService accounts,
      AuthenticationManager authentication,
      SecurityContextRepository contexts,
      HttpSessionCsrfTokenRepository csrf) {
    this.accounts = accounts;
    this.authentication = authentication;
    this.contexts = contexts;
    this.csrf = csrf;
  }

  /**
   * Kiểm tra Origin cùng nguồn nếu được gửi, khởi tạo phiên và trả token CSRF cùng trạng thái đăng nhập.
   */
  @PostMapping("/session")
  public Map<String, Object> session(HttpServletRequest request, HttpServletResponse response) {
    String origin = request.getHeader("Origin");
    if (origin != null) {
      URI supplied = URI.create(origin);
      URI actual = URI.create(request.getRequestURL().toString());

      if (!java.util.Objects.equals(supplied.getScheme(), actual.getScheme())
          || !java.util.Objects.equals(supplied.getAuthority(), actual.getAuthority()))
        throw new AccessDeniedException("FORBIDDEN_ORIGIN");
    }

    request.getSession();
    CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
    return Map.of(
        "session_id",
        publicSessionId(request),
        "csrf_token",
        token.getToken(),
        "authenticated",
        isAuthenticated());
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
   * Xác thực tài khoản, đổi ID phiên, lưu SecurityContext và cấp lại CSRF; chặn đổi sang tài khoản khác khi
   * chưa đăng xuất.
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
    return Map.of("user", UserResponse.of(accounts.viewProfile()), "csrf_token", token.getToken());
  }

  /**
   * Xóa danh tính và phiên cũ, tạo phiên ẩn danh mới cùng token CSRF mới.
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

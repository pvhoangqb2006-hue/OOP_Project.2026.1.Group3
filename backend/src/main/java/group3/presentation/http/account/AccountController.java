package group3.presentation.http.account;

import group3.application.account.AccountService;
import group3.presentation.contract.account.LoginRequest;
import group3.presentation.contract.account.RegisterRequest;
import group3.presentation.contract.account.UpdateProfileRequest;
import group3.presentation.contract.account.UserResponse;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.validation.Guard;
import jakarta.servlet.http.*;
import java.net.URI;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.context.*;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public final class AccountController {
  private final AccountService accounts;
  private final AuthenticationManager authentication;
  private final SecurityContextRepository contexts;
  private final HttpSessionCsrfTokenRepository csrf;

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

  @PostMapping("/auth/register")
  public ResponseEntity<UserResponse> register(@RequestBody RegisterRequest input) {
    return ResponseEntity.status(201)
        .body(
            UserResponse.of(
                accounts.register(
                    input.email(), input.password(), input.fullName(), input.phone())));
  }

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
    request.changeSessionId();
    request.getSession().setAttribute("public_session_id", java.util.UUID.randomUUID().toString());
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(result);
    SecurityContextHolder.setContext(context);
    contexts.saveContext(context, request, response);
    CsrfToken token = csrf.generateToken(request);
    csrf.saveToken(token, request, response);
    return Map.of("user", UserResponse.of(accounts.viewProfile()), "csrf_token", token.getToken());
  }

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

  @GetMapping("/users/me")
  public UserResponse me() {
    return UserResponse.of(accounts.viewProfile());
  }

  @PatchMapping("/users/me")
  public UserResponse profile(@RequestBody UpdateProfileRequest input) {
    return UserResponse.of(accounts.editProfile(input.fullName(), input.phone()));
  }

  private boolean isAuthenticated() {
    var a = SecurityContextHolder.getContext().getAuthentication();
    return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
  }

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

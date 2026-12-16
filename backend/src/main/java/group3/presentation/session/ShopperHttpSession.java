package group3.presentation.session;

import group3.application.account.AccountService;
import group3.application.profile.ProfileService;
import group3.domain.account.User;
import group3.domain.profile.VisitorProfile;
import group3.infrastructure.security.SessionProfile;
import group3.shared.exception.ConflictException;
import group3.shared.validation.Guard;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.stereotype.Component;

/** Quản lý vòng đời phiên HTTP cho storefront và REST. */
@Component
public final class ShopperHttpSession {
  private static final String PUBLIC_SESSION_ID = "public_session_id";

  private final AccountService accounts;
  private final ProfileService profiles;
  private final AuthenticationManager authentication;
  private final SecurityContextRepository contexts;
  private final HttpSessionCsrfTokenRepository csrf;
  private final boolean secureCookie;
  private final String profileCookieName;

  public ShopperHttpSession(
      AccountService accounts,
      ProfileService profiles,
      AuthenticationManager authentication,
      SecurityContextRepository contexts,
      HttpSessionCsrfTokenRepository csrf,
      @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookie,
      @Value("${fashion.session.profile-cookie-name:profile_token}") String profileCookieName) {
    this.accounts = accounts;
    this.profiles = profiles;
    this.authentication = authentication;
    this.contexts = contexts;
    this.csrf = csrf;
    this.secureCookie = secureCookie;
    this.profileCookieName = profileCookieName;
  }

  public record SessionInfo(
      String sessionId, String csrfToken, boolean authenticated, String profileId) {}

  public record LoginResult(User user, String csrfToken) {}

  public SessionInfo open(HttpServletRequest request, HttpServletResponse response) {
    HttpSession session = request.getSession();
    CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
    boolean authenticated = isAuthenticated();
    String sessionId = publicSessionId(session);
    String csrfToken = token.getToken();
    String profileId = authenticated ? null : bootstrapProfile(session, request, response);
    return new SessionInfo(sessionId, csrfToken, authenticated, profileId);
  }

  public LoginResult login(
      String email, String password, HttpServletRequest request, HttpServletResponse response) {
    if (isAuthenticated() && !accounts.viewProfile().getEmail().equals(Guard.email(email))) {
      throw new ConflictException("ACCOUNT_SWITCH_REQUIRES_LOGOUT");
    }
    var result =
        authentication.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(Guard.email(email), password));

    HttpSession session = request.getSession();
    request.changeSessionId();
    session.setAttribute(PUBLIC_SESSION_ID, UUID.randomUUID().toString());
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(result);
    SecurityContextHolder.setContext(context);
    contexts.saveContext(context, request, response);
    CsrfToken token = rotateCsrf(request, response);

    // Việc gộp dữ liệu cần danh tính đã xác thực để xác định đúng chủ sở hữu.
    if (session.getAttribute(SessionProfile.ATTRIBUTE) instanceof String profileId) {
      profiles.mergeIntoCurrentUser(profileId);
      session.removeAttribute(SessionProfile.ATTRIBUTE);
      expireProfileCookie(response);
    }
    return new LoginResult(accounts.viewProfile(), token.getToken());
  }

  public SessionInfo logout(HttpServletRequest request, HttpServletResponse response) {
    SecurityContextHolder.clearContext();
    HttpSession old = request.getSession(false);
    if (old != null) old.invalidate();
    HttpSession session = request.getSession();
    contexts.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
    CsrfToken token = rotateCsrf(request, response);
    expireProfileCookie(response);
    return new SessionInfo(publicSessionId(session), token.getToken(), false, null);
  }

  public void changePassword(String oldPassword, String newPassword, HttpServletRequest request) {
    accounts.changePassword(oldPassword, newPassword);
    request.changeSessionId();
  }

  private CsrfToken rotateCsrf(HttpServletRequest request, HttpServletResponse response) {
    CsrfToken token = csrf.generateToken(request);
    csrf.saveToken(token, request, response);
    return token;
  }

  private String bootstrapProfile(
      HttpSession session, HttpServletRequest request, HttpServletResponse response) {
    if (session.getAttribute(SessionProfile.ATTRIBUTE) instanceof String current
        && profiles.isUsable(current)) {
      return current;
    }
    String token = profileCookie(request);
    Optional<String> resumed = profiles.resumeProfile(token);
    String profileId;
    if (resumed.isPresent()) {
      profileId = resumed.get();
      writeProfileCookie(response, token, VisitorProfile.LIFETIME);
    } else {
      ProfileService.IssuedProfile issued = profiles.startProfile();
      writeProfileCookie(response, issued.token(), VisitorProfile.LIFETIME);
      profileId = issued.profileId();
    }
    session.setAttribute(SessionProfile.ATTRIBUTE, profileId);
    return profileId;
  }

  private void writeProfileCookie(HttpServletResponse response, String value, Duration maxAge) {
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        ResponseCookie.from(profileCookieName, value)
            .httpOnly(true)
            .secure(secureCookie)
            .sameSite("Lax")
            .path("/")
            .maxAge(maxAge)
            .build()
            .toString());
  }

  private void expireProfileCookie(HttpServletResponse response) {
    writeProfileCookie(response, "", Duration.ZERO);
  }

  private String profileCookie(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies != null) {
      for (Cookie cookie : cookies) {
        if (profileCookieName.equals(cookie.getName())) return cookie.getValue();
      }
    }
    return null;
  }

  private static boolean isAuthenticated() {
    var current = SecurityContextHolder.getContext().getAuthentication();
    return current != null
        && current.isAuthenticated()
        && !(current instanceof AnonymousAuthenticationToken);
  }

  private static String publicSessionId(HttpSession session) {
    String id = (String) session.getAttribute(PUBLIC_SESSION_ID);
    if (id == null) {
      id = UUID.randomUUID().toString();
      session.setAttribute(PUBLIC_SESSION_ID, id);
    }
    return id;
  }
}

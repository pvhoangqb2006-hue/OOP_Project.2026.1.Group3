package group3.infrastructure.security;

import group3.application.port.security.CurrentProfile;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Đọc ID hồ sơ ẩn danh mà backend đã lưu trong phiên HTTP; trả null khi không ở trong yêu cầu HTTP hoặc phiên
 * chưa có hồ sơ.
 */
@Component
public final class SessionProfile implements CurrentProfile {
  // Tên thuộc tính phiên chứa ID hồ sơ ẩn danh.
  public static final String ATTRIBUTE = "profile_id";

  /**
   * Lấy ID hồ sơ từ phiên hiện có mà không tạo phiên mới.
   */
  @Override
  public String profileId() {
    HttpSession session = currentSession();
    return session != null && session.getAttribute(ATTRIBUTE) instanceof String id ? id : null;
  }

  @Override
  public Instant sessionStartedAt() {
    HttpSession session = currentSession();
    return session == null ? null : Instant.ofEpochMilli(session.getCreationTime());
  }

  private static HttpSession currentSession() {
    RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
    if (!(attributes instanceof ServletRequestAttributes servlet)) return null;
    return servlet.getRequest().getSession(false);
  }
}

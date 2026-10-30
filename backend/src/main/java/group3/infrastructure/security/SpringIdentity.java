package group3.infrastructure.security;

import group3.application.port.security.CurrentIdentity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Đọc ID người dùng từ SecurityContext của Spring; trả null khi chưa xác thực hoặc chỉ có danh tính ẩn danh.
 */
@Component
public final class SpringIdentity implements CurrentIdentity {
  /**
   * Đọc tên xác thực đang lưu dưới dạng ID; trả null cho phiên chưa xác thực hoặc ẩn danh.
   */  @Override

  public String userId() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken
        ? null
        : authentication.getName();
  }
}

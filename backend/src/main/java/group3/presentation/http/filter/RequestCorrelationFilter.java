package group3.presentation.http.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.session.web.http.SessionRepositoryFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gắn UUID truy vết và hủy phiên có tuổi từ 24 giờ, sau khi Spring Session bọc yêu cầu.
 */
@Component("requestCorrelationFilter")
@Order(SessionRepositoryFilter.DEFAULT_ORDER + 1)
public final class RequestCorrelationFilter extends OncePerRequestFilter {
  /**
   * Gắn request_id vào yêu cầu và X-Request-Id vào phản hồi, hủy phiên đủ 24 giờ rồi chuyển tiếp chuỗi lọc.
   */  @Override

  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String id = UUID.randomUUID().toString();
    request.setAttribute("request_id", id);
    response.setHeader("X-Request-Id", id);
    HttpSession session = request.getSession(false);
    if (session != null
        && System.currentTimeMillis() - session.getCreationTime()
            >= Duration.ofHours(24).toMillis()) session.invalidate();
    chain.doFilter(request, response);
  }
}

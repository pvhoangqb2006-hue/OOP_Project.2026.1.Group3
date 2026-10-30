package group3.presentation.http.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Bộ lọc chạy trước các bộ lọc khác, gắn UUID truy vết cho mỗi yêu cầu và hủy phiên có tuổi từ 24 giờ.
 */
@Component("requestCorrelationFilter")
@Order(Ordered.HIGHEST_PRECEDENCE)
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

package group3.web.tracking;

import group3.application.tracking.TrackingService;
import group3.application.tracking.TrackingService.EventCommand;
import group3.domain.tracking.EventType;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.recommendation.RecommendationResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

@Component
public final class StorefrontTracking {
  private static final String VISIT_ATTRIBUTE = "store.visit";
  private static final long MAX_DWELL_MILLIS = Duration.ofHours(24).toMillis();

  private final TrackingService events;

  public StorefrontTracking(TrackingService events) {
    this.events = events;
  }

  private record Visit(String articleId, String recommendationId, long start) implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
  }

  public void finishDetail(HttpSession session, HttpServletRequest request) {
    var visit = (Visit) session.getAttribute(VISIT_ATTRIBUTE);
    if (visit == null
        || ("/product".equals(request.getRequestURI())
            && visit.articleId().equals(request.getParameter("id")))) {
      return;
    }
    session.removeAttribute(VISIT_ATTRIBUTE);
    long dwell = Math.clamp(System.currentTimeMillis() - visit.start(), 0L, MAX_DWELL_MILLIS);
    send(EventType.VIEW, visit.articleId(), visit.recommendationId(), dwell);
  }

  public void open(HttpSession session, String articleId, String recommendationId) {
    var last = (Visit) session.getAttribute(VISIT_ATTRIBUTE);
    if (last != null && last.articleId().equals(articleId)) return;
    send(EventType.CLICK, articleId, recommendationId, null);
    session.setAttribute(
        VISIT_ATTRIBUTE, new Visit(articleId, recommendationId, System.currentTimeMillis()));
  }

  public RecommendationResponse strip(Supplier<RecommendationResponse> load) {
    try {
      var recommendations = load.get();
      impressions(
          recommendations.items().stream().map(RecommendationResponse.Item::article).toList(),
          recommendations.requestId());
      return recommendations;
    } catch (RuntimeException unavailable) {
      return null;
    }
  }

  public void impressions(List<ArticleSummaryResponse> articles, String recommendationId) {
    if (articles.isEmpty()) return;
    var batch =
        articles.stream()
            .map(article -> event(EventType.IMPRESSION, article.articleId(), recommendationId, null))
            .toList();
    try {
      events.recordBatch(batch);
    } catch (RuntimeException ignored) {
      // Tracking is supplemental to browsing.
    }
  }

  private void send(EventType type, String articleId, String recommendationId, Long dwell) {
    try {
      events.record(event(type, articleId, recommendationId, dwell));
    } catch (RuntimeException ignored) {
      // Tracking is supplemental to browsing.
    }
  }

  private static EventCommand event(
      EventType type, String articleId, String recommendationId, Long dwell) {
    return new EventCommand(
        UUID.randomUUID().toString(), type.name(), articleId, recommendationId, Instant.now(), dwell);
  }
}

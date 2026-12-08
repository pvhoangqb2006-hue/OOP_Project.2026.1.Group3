package group3.storefront;

import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.tracking.TrackEventRequest;
import group3.presentation.contract.tracking.TrackEventBatchRequest;
import group3.presentation.http.tracking.EventController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import group3.presentation.contract.recommendation.RecommendationResponse;
import java.util.function.Supplier;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
class StoreTracking {
    private final EventController events;
    StoreTracking(EventController events) { this.events = events; }

    private record Visit(String id, String recommendation, long start) {}

    void finishDetail(HttpSession session, HttpServletRequest request) {
        var visit = (Visit) session.getAttribute("store.visit");
        if (visit == null || ("/product".equals(request.getRequestURI()) && visit.id.equals(request.getParameter("id")))) return;
        session.removeAttribute("store.visit");
        long dwell = Math.clamp(System.currentTimeMillis() - visit.start, 0L, 86400000L);
        send("VIEW", visit.id, visit.recommendation, dwell);
    }

    void open(HttpSession session, String id, String recommendation) {
        var last = (Visit) session.getAttribute("store.visit");
        if (last != null && last.id.equals(id)) return;
        send("CLICK", id, recommendation, null);
        session.setAttribute("store.visit", new Visit(id, recommendation, System.currentTimeMillis()));
    }

    RecommendationResponse strip(Supplier<RecommendationResponse> load) {
        try {
            var rec = load.get();
            impressions(rec.items().stream().map(RecommendationResponse.Item::article).toList(), rec.requestId());
            return rec;
        } catch (RuntimeException unavailable) { return null; }
    }

    void impressions(List<ArticleSummaryResponse> articles, String recommendation) {
        if (articles.isEmpty()) return;
        var batch = articles.stream().map(a -> event("IMPRESSION", a.articleId(), recommendation, null)).toList();
        try { events.batch(new TrackEventBatchRequest(batch)); }
        catch (RuntimeException ignored) { /* Analytics do not block browsing. */ }
    }

    private void send(String type, String id, String rec, Long dwell) {
        try { events.track(event(type, id, rec, dwell)); }
        catch (RuntimeException ignored) { /* Analytics do not block browsing. */ }
    }

    private TrackEventRequest event(String type, String id, String rec, Long dwell) {
        return new TrackEventRequest(UUID.randomUUID().toString(), type, id, rec, Instant.now(), dwell);
    }
}

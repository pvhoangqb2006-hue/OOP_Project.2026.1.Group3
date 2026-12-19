package group3.application.port.recommendation;

import group3.application.port.recommendation.RecommendationContext.Interaction;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Indexed read access to store purchase and engagement evidence. */
public interface RecommendationSignalReader {
  record Purchase(String productId, Instant placedAt) {}
  record Activity(List<Interaction> history, Map<String, Integer> totals) {}
  List<Purchase> purchases(String customerId, Instant now);
  Map<String, Integer> recentSales(Instant from, Instant now);
  Activity recentActivity(Set<String> owners, Instant from, Instant now);
  Map<String, Integer> boughtTogether(String anchorId);
}

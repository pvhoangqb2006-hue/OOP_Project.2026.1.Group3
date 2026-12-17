package group3.web.catalog.recommendation;

import group3.presentation.contract.catalog.ArticleSummaryResponse;
import java.util.List;

public record RecommendationRail(
    String railId,
    String title,
    String subtitle,
    String requestId,
    List<RecommendationCard> items) {

  public RecommendationRail {
    items = items == null ? List.of() : List.copyOf(items);
  }

  public record RecommendationCard(ArticleSummaryResponse article, String reasonCode) {}

  public boolean isEmpty() {
    return items.isEmpty();
  }

  public static RecommendationRail empty(String railId, String title, String subtitle) {
    return new RecommendationRail(railId, title, subtitle, null, List.of());
  }
}

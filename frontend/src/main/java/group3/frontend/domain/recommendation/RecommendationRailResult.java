package group3.frontend.domain.recommendation;

import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import java.util.List;
import java.util.Map;

public record RecommendationRailResult(
    List<ArticleSummary> items, Map<String, String> reasonByArticleId, String requestId) {
  public static RecommendationRailResult empty() {
    return new RecommendationRailResult(List.of(), Map.of(), null);
  }
}

package group3.frontend.domain.recommendation;

import group3.frontend.api.CatalogApi;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.RecommendationItem;
import group3.frontend.api.dto.CatalogDtos.Recommendations;
import group3.frontend.api.dto.CatalogDtos.Sku;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RelatedPicksStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "related";
  }

  @Override
  public String title(ArticleDetail anchor, Sku selectedSku) {
    return "Popular picks with this item";
  }

  @Override
  public String subtitle(ArticleDetail anchor, Sku selectedSku) {
    return "Curated pairings and frequently bought together styles";
  }

  @Override
  public RecommendationRailResult fetch(
      ArticleDetail anchor, Sku selectedSku, CatalogApi api, int limit)
      throws IOException, InterruptedException {
    Recommendations rec = api.getRelatedRecommendations(anchor.articleId(), limit);
    if (rec == null || rec.items() == null || rec.items().isEmpty()) {
      return RecommendationRailResult.empty();
    }
    List<ArticleSummary> items = new ArrayList<>();
    Map<String, String> reasons = new LinkedHashMap<>();
    for (RecommendationItem item : rec.items()) {
      if (item == null || item.article() == null) {
        continue;
      }
      ArticleSummary summary = item.article();
      if (anchor.articleId().equals(summary.articleId())) {
        continue;
      }
      items.add(summary);
      if (item.reasonCode() != null && !item.reasonCode().isBlank()) {
        reasons.put(summary.articleId(), item.reasonCode());
      }
      if (items.size() >= limit) {
        break;
      }
    }
    return new RecommendationRailResult(List.copyOf(items), Map.copyOf(reasons), rec.requestId());
  }
}

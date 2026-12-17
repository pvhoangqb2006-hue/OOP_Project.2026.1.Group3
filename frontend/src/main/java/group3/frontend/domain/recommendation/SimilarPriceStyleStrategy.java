package group3.frontend.domain.recommendation;

import group3.frontend.api.CatalogApi;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.ArticlePage;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.Sku;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SimilarPriceStyleStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "similar";
  }

  @Override
  public String title(ArticleDetail anchor, Sku selectedSku) {
    return "Similar style & price";
  }

  @Override
  public String subtitle(ArticleDetail anchor, Sku selectedSku) {
    return "Comparable essentials in a similar price range";
  }

  @Override
  public RecommendationRailResult fetch(
      ArticleDetail anchor, Sku selectedSku, CatalogApi api, int limit)
      throws IOException, InterruptedException {
    ArticlePage page = api.listSimilarArticles(anchor.articleId());
    if (page == null || page.items() == null) {
      return RecommendationRailResult.empty();
    }
    List<ArticleSummary> items =
        page.items().stream()
            .filter(item -> item != null && !anchor.articleId().equals(item.articleId()))
            .limit(limit)
            .toList();
    Map<String, String> reasons = new LinkedHashMap<>();
    for (ArticleSummary item : items) {
      reasons.put(item.articleId(), "SIMILAR_CATEGORY");
    }
    return new RecommendationRailResult(items, Map.copyOf(reasons), null);
  }
}

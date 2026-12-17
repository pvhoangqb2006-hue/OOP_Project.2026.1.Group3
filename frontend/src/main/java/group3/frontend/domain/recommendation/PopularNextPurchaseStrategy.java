package group3.frontend.domain.recommendation;

import group3.frontend.api.CatalogApi;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.CatalogPage;
import group3.frontend.api.dto.CatalogDtos.Sku;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PopularNextPurchaseStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "popular-next";
  }

  @Override
  public String title(ArticleDetail anchor, Sku selectedSku) {
    return "Most popular next purchases";
  }

  @Override
  public String subtitle(ArticleDetail anchor, Sku selectedSku) {
    return "Best-selling pieces shoppers explore after viewing this item";
  }

  @Override
  public RecommendationRailResult fetch(
      ArticleDetail anchor, Sku selectedSku, CatalogApi api, int limit)
      throws IOException, InterruptedException {
    String categoryId =
        anchor != null && anchor.category() != null ? anchor.category().categoryId() : null;
    List<ArticleSummary> items = List.of();
    if (categoryId != null && !categoryId.isBlank()) {
      CatalogPage categoryPopular =
          api.listArticles(
              new CatalogFilter("", categoryId, null, null, null, null, null, "BEST_SELLING"),
              null,
              limit + 1);
      if (categoryPopular != null && categoryPopular.items() != null) {
        items =
            categoryPopular.items().stream()
                .filter(item -> item != null && !anchor.articleId().equals(item.articleId()))
                .limit(limit)
                .toList();
      }
    }
    if (items.isEmpty()) {
      CatalogPage globalPopular =
          api.listArticles(
              new CatalogFilter("", null, null, null, null, null, null, "BEST_SELLING"),
              null,
              limit + 1);
      if (globalPopular != null && globalPopular.items() != null) {
        items =
            globalPopular.items().stream()
                .filter(item -> item != null && !anchor.articleId().equals(item.articleId()))
                .limit(limit)
                .toList();
      }
    }
    Map<String, String> reasons = new LinkedHashMap<>();
    for (ArticleSummary item : items) {
      reasons.put(item.articleId(), "POPULAR");
    }
    return new RecommendationRailResult(items, Map.copyOf(reasons), null);
  }
}

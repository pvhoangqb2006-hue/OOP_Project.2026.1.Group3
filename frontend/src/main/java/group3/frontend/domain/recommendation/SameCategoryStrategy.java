package group3.frontend.domain.recommendation;

import group3.frontend.api.CatalogApi;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.CatalogPage;
import group3.frontend.api.dto.CatalogDtos.Sku;
import java.io.IOException;
import java.util.List;
import java.util.Map;

public final class SameCategoryStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "category";
  }

  @Override
  public String title(ArticleDetail anchor, Sku selectedSku) {
    if (anchor != null && anchor.category() != null && anchor.category().name() != null) {
      return "More in " + anchor.category().name();
    }
    return "More in this category";
  }

  @Override
  public String subtitle(ArticleDetail anchor, Sku selectedSku) {
    return "Explore other silhouettes in the same clothing category";
  }

  @Override
  public RecommendationRailResult fetch(
      ArticleDetail anchor, Sku selectedSku, CatalogApi api, int limit)
      throws IOException, InterruptedException {
    if (anchor == null || anchor.category() == null || anchor.category().categoryId() == null) {
      return RecommendationRailResult.empty();
    }
    CatalogPage page =
        api.listArticles(
            new CatalogFilter(
                "", anchor.category().categoryId(), null, null, null, null, null, null),
            null,
            limit + 1);
    if (page == null || page.items() == null) {
      return RecommendationRailResult.empty();
    }
    List<ArticleSummary> items =
        page.items().stream()
            .filter(item -> item != null && !anchor.articleId().equals(item.articleId()))
            .limit(limit)
            .toList();
    return new RecommendationRailResult(items, Map.of(), null);
  }
}

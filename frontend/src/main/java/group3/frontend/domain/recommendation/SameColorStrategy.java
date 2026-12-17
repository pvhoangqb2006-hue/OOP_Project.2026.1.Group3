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

public final class SameColorStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "color";
  }

  @Override
  public String title(ArticleDetail anchor, Sku selectedSku) {
    String color = resolveColor(anchor, selectedSku);
    return color == null ? "Similar in color" : "Similar in color · " + color;
  }

  @Override
  public String subtitle(ArticleDetail anchor, Sku selectedSku) {
    return "Pieces sharing this colorway from the collection";
  }

  @Override
  public boolean respondsToColorChange() {
    return true;
  }

  @Override
  public RecommendationRailResult fetch(
      ArticleDetail anchor, Sku selectedSku, CatalogApi api, int limit)
      throws IOException, InterruptedException {
    String color = resolveColor(anchor, selectedSku);
    if (color == null) {
      return RecommendationRailResult.empty();
    }
    CatalogPage page =
        api.listArticles(
            new CatalogFilter("", null, null, null, null, null, color, null), null, limit + 1);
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

  public static String resolveColor(ArticleDetail anchor, Sku selectedSku) {
    if (selectedSku != null && selectedSku.color() != null && !selectedSku.color().isBlank()) {
      return selectedSku.color().strip();
    }
    if (anchor != null && anchor.skus() != null) {
      for (Sku sku : anchor.skus()) {
        if (sku != null && sku.color() != null && !sku.color().isBlank()) {
          return sku.color().strip();
        }
      }
    }
    return null;
  }
}

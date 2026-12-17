package group3.web.catalog.recommendation;

import group3.application.catalog.CatalogQuery;
import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.web.catalog.recommendation.RecommendationRail.RecommendationCard;
import group3.web.tracking.StorefrontTracking;
import java.util.List;

public final class SameColorStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "same-color";
  }

  @Override
  public String title(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    String color = resolveColor(anchor, selectedSku);
    return color == null ? "Similar in color" : "More in " + color;
  }

  @Override
  public String subtitle(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    return "Matching pieces in the same color group";
  }

  @Override
  public RecommendationRail evaluate(
      ArticleDetailResponse anchor,
      SkuResponse selectedSku,
      CatalogService catalog,
      RecommendationService recommendations,
      StorefrontTracking tracking,
      int limit) {
    String railTitle = title(anchor, selectedSku);
    String railSubtitle = subtitle(anchor, selectedSku);
    String color = resolveColor(anchor, selectedSku);
    if (anchor == null || catalog == null || color == null || limit < 1) {
      return RecommendationRail.empty(railId(), railTitle, railSubtitle);
    }
    CatalogService.Page page =
        catalog.page(
            new CatalogQuery(null, null, null, null, null, null, color, null), null, limit + 1);
    if (page == null || page.items() == null || page.items().isEmpty()) {
      return RecommendationRail.empty(railId(), railTitle, railSubtitle);
    }
    List<ArticleSummaryResponse> summaries =
        page.items().stream()
            .filter(product -> product != null && !anchor.articleId().equals(product.getId()))
            .limit(limit)
            .map(ArticleSummaryResponse::of)
            .toList();
    if (tracking != null && !summaries.isEmpty()) {
      tracking.impressions(summaries, null);
    }
    List<RecommendationCard> cards =
        summaries.stream().map(summary -> new RecommendationCard(summary, "SAME_COLOR")).toList();
    return new RecommendationRail(railId(), railTitle, railSubtitle, null, cards);
  }

  public static String resolveColor(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    if (selectedSku != null && selectedSku.color() != null && !selectedSku.color().isBlank()) {
      return selectedSku.color().strip();
    }
    if (anchor != null && anchor.skus() != null) {
      for (SkuResponse sku : anchor.skus()) {
        if (sku != null && sku.color() != null && !sku.color().isBlank()) {
          return sku.color().strip();
        }
      }
    }
    return null;
  }
}

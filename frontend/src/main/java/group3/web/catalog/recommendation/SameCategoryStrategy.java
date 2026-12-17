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

public final class SameCategoryStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "same-category";
  }

  @Override
  public String title(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    if (anchor != null && anchor.category() != null && anchor.category().name() != null) {
      return "More in " + anchor.category().name();
    }
    return "Same clothing category";
  }

  @Override
  public String subtitle(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    return "Explore more silhouettes in this clothing category";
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
    if (anchor == null
        || catalog == null
        || anchor.category() == null
        || anchor.category().categoryId() == null
        || anchor.category().categoryId().isBlank()
        || limit < 1) {
      return RecommendationRail.empty(railId(), railTitle, railSubtitle);
    }
    CatalogService.Page page =
        catalog.page(CatalogQuery.byCategory(anchor.category().categoryId()), null, limit + 1);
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
        summaries.stream()
            .map(summary -> new RecommendationCard(summary, "SIMILAR_CATEGORY"))
            .toList();
    return new RecommendationRail(railId(), railTitle, railSubtitle, null, cards);
  }
}

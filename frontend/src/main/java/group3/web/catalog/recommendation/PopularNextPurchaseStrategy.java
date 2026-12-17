package group3.web.catalog.recommendation;

import group3.application.catalog.CatalogQuery;
import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.domain.catalog.ProductSort;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.web.catalog.recommendation.RecommendationRail.RecommendationCard;
import group3.web.tracking.StorefrontTracking;
import java.util.List;

public final class PopularNextPurchaseStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "popular-next";
  }

  @Override
  public String title(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    return "Most popular next purchases";
  }

  @Override
  public String subtitle(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    return "Best-selling pieces shoppers explore after viewing this item";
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
    if (anchor == null || catalog == null || limit < 1) {
      return RecommendationRail.empty(railId(), railTitle, railSubtitle);
    }
    String categoryId = anchor.category() != null ? anchor.category().categoryId() : null;
    List<ArticleSummaryResponse> summaries = List.of();
    if (categoryId != null && !categoryId.isBlank()) {
      CatalogService.Page categoryPopular =
          catalog.page(
              new CatalogQuery(
                  null, categoryId, null, null, null, null, null, ProductSort.BEST_SELLING),
              null,
              limit + 1);
      if (categoryPopular != null && categoryPopular.items() != null) {
        summaries =
            categoryPopular.items().stream()
                .filter(product -> product != null && !anchor.articleId().equals(product.getId()))
                .limit(limit)
                .map(ArticleSummaryResponse::of)
                .toList();
      }
    }
    if (summaries.isEmpty()) {
      CatalogService.Page globalPopular =
          catalog.page(
              new CatalogQuery(
                  null, null, null, null, null, null, null, ProductSort.BEST_SELLING),
              null,
              limit + 1);
      if (globalPopular != null && globalPopular.items() != null) {
        summaries =
            globalPopular.items().stream()
                .filter(product -> product != null && !anchor.articleId().equals(product.getId()))
                .limit(limit)
                .map(ArticleSummaryResponse::of)
                .toList();
      }
    }
    if (tracking != null && !summaries.isEmpty()) {
      tracking.impressions(summaries, null);
    }
    List<RecommendationCard> cards =
        summaries.stream().map(summary -> new RecommendationCard(summary, "POPULAR")).toList();
    return new RecommendationRail(railId(), railTitle, railSubtitle, null, cards);
  }
}

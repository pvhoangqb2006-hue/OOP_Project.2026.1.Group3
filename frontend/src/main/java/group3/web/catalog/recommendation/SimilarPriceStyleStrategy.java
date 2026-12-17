package group3.web.catalog.recommendation;

import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.domain.catalog.Product;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.web.catalog.recommendation.RecommendationRail.RecommendationCard;
import group3.web.tracking.StorefrontTracking;
import java.util.List;

public final class SimilarPriceStyleStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "similar";
  }

  @Override
  public String title(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    return "Similar style & price";
  }

  @Override
  public String subtitle(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    return "Comparable essentials in a similar price range";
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
    List<Product> similar = catalog.viewSimilarProducts(anchor.articleId());
    if (similar == null || similar.isEmpty()) {
      return RecommendationRail.empty(railId(), railTitle, railSubtitle);
    }
    List<ArticleSummaryResponse> summaries =
        similar.stream()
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

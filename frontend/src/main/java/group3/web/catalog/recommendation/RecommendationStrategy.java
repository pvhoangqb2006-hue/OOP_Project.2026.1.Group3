package group3.web.catalog.recommendation;

import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.web.tracking.StorefrontTracking;
import java.util.List;

public interface RecommendationStrategy {
  String railId();

  String title(ArticleDetailResponse anchor, SkuResponse selectedSku);

  String subtitle(ArticleDetailResponse anchor, SkuResponse selectedSku);

  RecommendationRail evaluate(
      ArticleDetailResponse anchor,
      SkuResponse selectedSku,
      CatalogService catalog,
      RecommendationService recommendations,
      StorefrontTracking tracking,
      int limit);

  static List<RecommendationStrategy> defaultProductDetailStrategies() {
    return List.of(
        new RelatedPicksStrategy(),
        new SameColorStrategy(),
        new SameCategoryStrategy(),
        new PopularNextPurchaseStrategy(),
        new SimilarPriceStyleStrategy());
  }
}

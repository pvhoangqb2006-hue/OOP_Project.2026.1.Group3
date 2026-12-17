package group3.frontend.domain.recommendation;

import group3.frontend.api.CatalogApi;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.Sku;
import java.io.IOException;
import java.util.List;

public interface RecommendationStrategy {
  String railId();

  String title(ArticleDetail anchor, Sku selectedSku);

  String subtitle(ArticleDetail anchor, Sku selectedSku);

  default boolean respondsToColorChange() {
    return false;
  }

  RecommendationRailResult fetch(
      ArticleDetail anchor, Sku selectedSku, CatalogApi api, int limit)
      throws IOException, InterruptedException;

  static List<RecommendationStrategy> defaultProductDetailStrategies() {
    return List.of(
        new RelatedPicksStrategy(),
        new SameColorStrategy(),
        new SameCategoryStrategy(),
        new PopularNextPurchaseStrategy(),
        new SimilarPriceStyleStrategy());
  }
}

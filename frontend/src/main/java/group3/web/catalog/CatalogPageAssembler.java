package group3.web.catalog;

import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.domain.cart.Cart;
import group3.domain.recommendation.RecommendationPlacement;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.presentation.contract.recommendation.RecommendationResponse;
import group3.web.tracking.StorefrontTracking;
import group3.web.view.StoreLayoutView.Basket;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
final class CatalogPageAssembler {
  private final CatalogService catalog;
  private final RecommendationService recommendations;
  private final StorefrontTracking tracking;

  CatalogPageAssembler(
      CatalogService catalog, RecommendationService recommendations, StorefrontTracking tracking) {
    this.catalog = catalog;
    this.recommendations = recommendations;
    this.tracking = tracking;
  }

  ProductPage product(
      String id, String sku, String recommendationId, int photo, Basket basket, HttpSession session) {
    var item = ArticleDetailResponse.of(catalog.viewProductDetails(id));
    var selected = selectSku(item.skus(), sku);
    var gallery = new ProductPage.Gallery(item.images(), photo);
    var form = item.purchasable() ? addToCart(selected, basket) : null;

    tracking.open(session, id, recommendationId);
    var related = tracking.strip(
        () -> RecommendationResponse.of(recommendations.recommend(RecommendationPlacement.RELATED, id, 4)));
    var similar = catalog.viewSimilarProducts(id).stream().map(ArticleSummaryResponse::of).toList();
    tracking.impressions(similar, null);

    return new ProductPage(item, selected, gallery, recommendationId, form, related, similar);
  }

  private static SkuResponse selectSku(List<SkuResponse> skus, String requestedSku) {
    var available = skus.stream()
        .filter(sku -> sku.availableQuantity() > 0 && "IN_STOCK".equals(sku.availability()))
        .toList();
    return available.stream()
        .filter(sku -> sku.skuId().equals(requestedSku))
        .findFirst()
        .orElse(available.isEmpty() ? null : available.getFirst());
  }

  private static ProductPage.AddToCartView addToCart(SkuResponse selected, Basket basket) {
    if (selected == null || basket == null) return null;
    int existing = basket.quantityOf(selected.skuId());
    int remaining = Math.max(0, Math.min(Cart.MAX_QUANTITY, selected.availableQuantity()) - existing);
    return new ProductPage.AddToCartView(
        selected.skuId(), existing, remaining, basket.revision(), UUID.randomUUID().toString());
  }
}

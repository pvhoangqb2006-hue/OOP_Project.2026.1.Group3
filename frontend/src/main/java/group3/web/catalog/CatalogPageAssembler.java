package group3.web.catalog;

import group3.application.catalog.CatalogDirectory;
import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.domain.cart.Cart;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.presentation.contract.recommendation.RecommendationResponse;
import group3.web.tracking.StorefrontTracking;
import group3.web.view.StoreLayoutView;
import group3.web.view.StoreLayoutView.Basket;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
final class CatalogPageAssembler {
  private static final int RECOMMENDATION_RAIL_LIMIT = 30;

  private final CatalogService catalog;
  private final RecommendationService recommendations;
  private final StorefrontTracking tracking;

  CatalogPageAssembler(
      CatalogService catalog,
      RecommendationService recommendations,
      StorefrontTracking tracking) {
    this.catalog = catalog;
    this.recommendations = recommendations;
    this.tracking = tracking;
  }

  ProductPage product(
      String id, String sku, String size, String recommendationId, int photo,
      StoreLayoutView layout, HttpSession session) {
    var item = ArticleDetailResponse.of(catalog.viewProductDetails(id));
    var selected = selectSku(item.skus(), sku, size);
    var gallery = new ProductPage.Gallery(item.images(), photo);
    var colors = colorChoices(layout.navigation().directory(), id);
    var form = item.purchasable() ? addToCart(selected, layout.basket()) : null;

    tracking.open(session, id, recommendationId);

    var selection = layout.navigation().directory().select(
        new CatalogDirectory.Branch(null, null, null, null, null));
    var related = tracking.strip(() -> RecommendationResponse.of(
        recommendations.recommendForProduct(id, RECOMMENDATION_RAIL_LIMIT, selection.productKeys())));

    return new ProductPage(item, selected, gallery, colors, recommendationId, form, related);
  }

  private static List<ProductPage.ColorChoice> colorChoices(CatalogDirectory directory, String id) {
    var family = directory.articleFamily(id);
    return family.stream().map(article -> {
      String color = String.join(", ", article.colors());
      long sameColor = family.stream().filter(other -> other.colors().equals(article.colors())).count();
      String label = sameColor > 1 && article.pattern() != null
          ? color + " · " + article.pattern() : color;
      long sameAppearance = family.stream().filter(other -> other.colors().equals(article.colors())
          && java.util.Objects.equals(other.pattern(), article.pattern())).count();
      if (sameAppearance > 1) label += " · " + article.id();
      return new ProductPage.ColorChoice(article.id(), label, article.imageUrl(), id.equals(article.id()));
    }).toList();
  }

  private static SkuResponse selectSku(List<SkuResponse> skus, String requestedSku, String preferredSize) {
    var available = skus.stream()
        .filter(sku -> sku.availableQuantity() > 0 && "IN_STOCK".equals(sku.availability()))
        .toList();
    return available.stream()
        .filter(sku -> sku.skuId().equals(requestedSku))
        .findFirst()
        .orElseGet(() -> available.stream()
            .filter(sku -> sku.size().equalsIgnoreCase(preferredSize))
            .findFirst().orElse(available.isEmpty() ? null : available.getFirst()));
  }

  private static ProductPage.AddToCartView addToCart(SkuResponse selected, Basket basket) {
    if (selected == null || basket == null) return null;
    int existing = basket.quantityOf(selected.skuId());
    int remaining = Math.max(0, Math.min(Cart.MAX_QUANTITY, selected.availableQuantity()) - existing);
    return new ProductPage.AddToCartView(
        selected.skuId(), existing, remaining, basket.revision(), UUID.randomUUID().toString());
  }
}

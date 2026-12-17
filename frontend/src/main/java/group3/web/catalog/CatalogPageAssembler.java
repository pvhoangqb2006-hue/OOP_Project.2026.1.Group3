package group3.web.catalog;

import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.domain.cart.Cart;
import group3.domain.recommendation.RecommendationPlacement;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.CategoryResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.presentation.contract.recommendation.RecommendationResponse;
import group3.web.catalog.recommendation.RecommendationRail;
import group3.web.catalog.recommendation.RecommendationStrategy;
import group3.web.catalog.taxonomy.CatalogTaxonomyRegistry;
import group3.web.catalog.taxonomy.StoreDepartment;
import group3.web.tracking.StorefrontTracking;
import group3.web.view.StoreLayoutView.Basket;
import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
final class CatalogPageAssembler {
  private static final int RECOMMENDATION_RAIL_LIMIT = 4;

  private final CatalogService catalog;
  private final RecommendationService recommendations;
  private final StorefrontTracking tracking;
  private final CatalogTaxonomyRegistry taxonomy;

  CatalogPageAssembler(
      CatalogService catalog,
      RecommendationService recommendations,
      StorefrontTracking tracking,
      CatalogTaxonomyRegistry taxonomy) {
    this.catalog = catalog;
    this.recommendations = recommendations;
    this.tracking = tracking;
    this.taxonomy = taxonomy;
  }

  ProductPage product(
      String id, String sku, String recommendationId, int photo, Basket basket, HttpSession session) {
    var item = ArticleDetailResponse.of(catalog.viewProductDetails(id));
    var selected = selectSku(item.skus(), sku);
    var gallery = new ProductPage.Gallery(item.images(), photo);
    var form = item.purchasable() ? addToCart(selected, basket) : null;

    tracking.open(session, id, recommendationId);

    List<CategoryResponse> categories =
        catalog.getCategories().stream().map(CategoryResponse::of).toList();
    StoreDepartment department = taxonomy.resolveDepartmentForCategory(item.category()).orElse(null);
    String departmentName = department == null ? null : department.displayName();
    String departmentHref =
        department == null ? null : department.defaultFilter(categories).toShopHref(department.code());

    List<RecommendationRail> recommendationRails = new ArrayList<>();
    for (RecommendationStrategy strategy : RecommendationStrategy.defaultProductDetailStrategies()) {
      RecommendationRail rail =
          strategy.evaluate(
              item, selected, catalog, recommendations, tracking, RECOMMENDATION_RAIL_LIMIT);
      if (rail != null && !rail.isEmpty()) {
        recommendationRails.add(rail);
      }
    }

    RecommendationResponse related =
        recommendationRails.stream()
            .filter(rail -> "related".equals(rail.railId()))
            .findFirst()
            .map(
                rail ->
                    new RecommendationResponse(
                        rail.requestId(),
                        RecommendationPlacement.RELATED,
                        "strategy",
                        false,
                        null,
                        rail.items().stream()
                            .map(card -> new RecommendationResponse.Item(card.article(), card.reasonCode()))
                            .toList()))
            .orElse(null);

    List<ArticleSummaryResponse> similar =
        recommendationRails.stream()
            .filter(rail -> "similar".equals(rail.railId()))
            .findFirst()
            .map(
                rail ->
                    rail.items().stream()
                        .map(RecommendationRail.RecommendationCard::article)
                        .toList())
            .orElse(List.of());

    return new ProductPage(
        item,
        selected,
        gallery,
        recommendationId,
        form,
        related,
        similar,
        departmentName,
        departmentHref,
        recommendationRails);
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

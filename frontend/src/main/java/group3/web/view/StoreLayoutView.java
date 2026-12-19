package group3.web.view;

import group3.presentation.contract.account.UserResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.web.catalog.taxonomy.CatalogNavigation;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record StoreLayoutView(
    UserResponse user,
    boolean shopper,
    List<ArticleSummaryResponse> saved,
    Set<String> savedIds,
    Basket basket,
    String path,
    String returnTo,
    CatalogNavigation navigation,
    String activeDepartment) {
  public StoreLayoutView {
    saved = List.copyOf(saved);
    savedIds = Set.copyOf(savedIds);
  }

  public int cartQuantity() {
    return basket == null ? 0 : basket.totalQuantity();
  }

  public record Basket(long revision, int totalQuantity, Map<String, Integer> quantities) {
    public Basket {
      quantities = Map.copyOf(quantities);
    }

    public int quantityOf(String sku) {
      return quantities.getOrDefault(sku, 0);
    }
  }
}

package group3.web.view;

import group3.application.account.AccountService;
import group3.application.cart.CartService;
import group3.application.catalog.CatalogService;
import group3.application.port.security.CurrentIdentity;
import group3.application.wishlist.WishlistService;
import group3.domain.account.Role;
import group3.domain.cart.Cart;
import group3.domain.cart.CartItem;
import group3.presentation.contract.account.UserResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.CategoryResponse;
import group3.web.catalog.taxonomy.CatalogTaxonomyRegistry;
import group3.web.catalog.taxonomy.TaxonomyModels.DepartmentMenuView;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public final class StoreLayoutAssembler {
  private final CurrentIdentity identity;
  private final AccountService accounts;
  private final CartService carts;
  private final WishlistService wishlist;
  private final CatalogService catalog;
  private final CatalogTaxonomyRegistry taxonomy;

  public StoreLayoutAssembler(
      CurrentIdentity identity,
      AccountService accounts,
      CartService carts,
      WishlistService wishlist,
      CatalogService catalog,
      CatalogTaxonomyRegistry taxonomy) {
    this.identity = identity;
    this.accounts = accounts;
    this.carts = carts;
    this.wishlist = wishlist;
    this.catalog = catalog;
    this.taxonomy = taxonomy;
  }

  public StoreLayoutView assemble(String path, String query) {
    var user = identity.userId() == null ? null : UserResponse.of(accounts.viewProfile());
    boolean shopper = user == null || user.role() == Role.CUSTOMER;
    var saved = shopper
        ? wishlist.viewWishlist().stream().map(ArticleSummaryResponse::of).toList()
        : List.<ArticleSummaryResponse>of();
    var savedIds = saved.stream().map(ArticleSummaryResponse::articleId).collect(Collectors.toSet());
    var basket = shopper ? basketView(carts.viewCart()) : null;
    String returnTo = query == null ? path : path + "?" + query;
    List<CategoryResponse> categories =
        catalog.getCategories().stream().map(CategoryResponse::of).toList();
    List<DepartmentMenuView> departments = taxonomy.menuViews(categories);
    String activeDepartment = parseActiveDepartment(query);
    return new StoreLayoutView(
        user, shopper, saved, savedIds, basket, path, returnTo, departments, activeDepartment);
  }

  private static String parseActiveDepartment(String query) {
    if (query == null || query.isBlank()) {
      return null;
    }
    String raw =
        UriComponentsBuilder.newInstance().query(query).build().getQueryParams().getFirst("dept");
    if (raw == null || raw.isBlank()) {
      return null;
    }
    return raw.strip().toUpperCase(Locale.ROOT);
  }

  private static StoreLayoutView.Basket basketView(Cart cart) {
    var quantities = cart.getItems().stream().collect(
        Collectors.toMap(line -> line.getVariant().getId(), CartItem::getQuantity, Integer::sum));
    return new StoreLayoutView.Basket(cart.getRevision(), cart.getTotalQuantity(), quantities);
  }
}

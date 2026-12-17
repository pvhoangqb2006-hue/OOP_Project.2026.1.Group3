package group3.web.preview;

import group3.application.account.AccountService;
import group3.application.cart.CartService;
import group3.application.catalog.CatalogService;
import group3.application.order.OrderService;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.refund.RefundService;
import group3.application.wishlist.WishlistService;
import group3.domain.account.Address;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductVariant;
import group3.domain.order.Order;
import group3.domain.order.PaymentMethod;
import group3.domain.order.Shipment;
import group3.presentation.session.ShopperHttpSession;
import group3.web.PreviewScreen;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@Profile("demo & web-preview & !postgres")
final class PreviewScenario {
  private static final String CUSTOMER_NAME = "Preview Buyer";
  private static final String CUSTOMER_PHONE = "0901000003";

  private final CatalogService catalog;
  private final CartService carts;
  private final WishlistService wishlist;
  private final AccountService accounts;
  private final ShopperHttpSession sessions;
  private final OrderService orders;
  private final RefundService refunds;
  private final UnitOfWork transactions;
  private final Repository<Order> storedOrders;

  PreviewScenario(
      CatalogService catalog,
      CartService carts,
      WishlistService wishlist,
      AccountService accounts,
      ShopperHttpSession sessions,
      OrderService orders,
      RefundService refunds,
      UnitOfWork transactions,
      Repository<Order> storedOrders) {
    this.catalog = catalog;
    this.carts = carts;
    this.wishlist = wishlist;
    this.accounts = accounts;
    this.sessions = sessions;
    this.orders = orders;
    this.refunds = refunds;
    this.transactions = transactions;
    this.storedOrders = storedOrders;
  }

  URI prepare(PreviewScreen screen, HttpServletRequest request, HttpServletResponse response) {
    if (screen.requiresCustomer() && request.getUserPrincipal() == null) {
      String email = "preview-" + UUID.randomUUID() + "@example.test";
      String password = UUID.randomUUID().toString();
      accounts.register(email, password, CUSTOMER_NAME, CUSTOMER_PHONE);
      sessions.login(email, password, request, response);
    }

    switch (screen) {
      case PRODUCT -> {
        return details(screen.path(), sampleProduct().getId());
      }
      case FAVORITES -> wishlist.addToWishlist(sampleProduct().getId());
      case CART, CHECKOUT -> prepareCart();
      case ORDERS -> placeOrder();
      case ORDER, CONFIRMATION -> {
        return details(screen.path(), placeOrder().getId());
      }
      case REFUNDS -> prepareRefund();
      default -> { }
    }
    return URI.create(screen.path());
  }

  private Product sampleProduct() {
    return catalog.browseProducts().stream()
        .filter(product -> product.getTotalStock() > 0)
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("No in-stock demo product is available."));
  }

  private void prepareCart() {
    var sku = sampleProduct().getVariants().stream().filter(ProductVariant::isInStock).findFirst().orElseThrow();
    carts.setQuantity(sku.getId(), 1, carts.viewCart().getRevision(), UUID.randomUUID().toString());
  }

  private Order placeOrder() {
    prepareCart();
    var quoted = carts.quotedCart();
    return orders.placeOrder(
        quoted.quote().getId(),
        quoted.cart().getRevision(),
        new Address(CUSTOMER_NAME, CUSTOMER_PHONE, "25 Sample Street", "Hanoi"),
        PaymentMethod.COD,
        null,
        UUID.randomUUID().toString());
  }

  private void prepareRefund() {
    String id = placeOrder().getId();
    transactions.run(() -> {
      Order order = storedOrders.getById(id);
      order.beginShipping();
      order.ship(new Shipment("PREVIEW-" + id.substring(0, 8), "Demo Delivery"));
      order.deliver();
      storedOrders.save(order);
    });
    refunds.requestRefund(id, "Sample return request");
  }

  private static URI details(String path, String id) {
    return UriComponentsBuilder.fromPath(path).queryParam("id", id).build().encode().toUri();
  }
}

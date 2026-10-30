package group3.application.catalog;

import group3.support.fixture.BackendFixture;
import group3.domain.cart.Cart;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng Recommendation; mỗi test có bộ dữ liệu độc lập. */
class RecommendationTests {
  @Test
  void deliveredPaidOrdersCreateBoughtTogetherSuggestions() {
    var f = new BackendFixture();
    String other = f.addProduct("Other", "Other Brand");
    String sku = f.tx.read(() -> f.products.getById(other).getVariants().getFirst().getId());
    f.cart(1);
    f.carts.setQuantity(sku, 1, f.carts.viewCart().getRevision(), "other");
    Order order = f.place(PaymentMethod.CARD);
    f.identity.set(f.staff);
    f.orders.createShipment(order.getId());
    f.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED);
    assertEquals(other, f.catalog.viewRelatedProducts(f.product).getFirst().getId());
    assertEquals(other, f.catalog.viewSimilarProducts(f.product).getFirst().getId());
  }

  @Test
  void cancelledAndUnpaidOrdersDoNotCreateBoughtTogetherSignals() {
    var f = new BackendFixture();
    String other = f.addProduct("Other", "Other Brand");
    String otherSku = f.tx.read(() -> f.products.getById(other).getVariants().getFirst().getId());
    f.cart(1);
    Cart current = f.carts.viewCart();
    f.carts.setQuantity(otherSku, 1, current.getRevision(), "other-cart");
    Order order = f.place(PaymentMethod.COD);
    f.orders.cancelOrder(order.getId());
    assertTrue(f.catalog.viewRelatedProducts(f.product).isEmpty());
    assertEquals(10, f.stock());
  }
}

package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng CheckoutIdempotency; mỗi test có bộ dữ liệu độc lập. */
class CheckoutIdempotencyTests {
  @Test
  void orderRetryKeepsOriginalResponseAfterTheResourceChanges() {
    var f = new BackendFixture();
    f.cart(1);
    var quoted = f.carts.quotedCart();
    Order first =
        f.orders.placeOrder(
            quoted.quote().getId(),
            quoted.cart().getRevision(),
            f.address,
            PaymentMethod.CARD,
            null,
            "original-response");
    f.orders.cancelOrder(first.getId());
    Order replay =
        f.orders.placeOrder(
            quoted.quote().getId(),
            quoted.cart().getRevision(),
            f.address,
            PaymentMethod.CARD,
            null,
            "original-response");
    assertEquals(OrderStatus.CONFIRMED, replay.getStatus());
    assertEquals(OrderStatus.CANCELLED, f.orders.viewOrderDetails(first.getId()).getStatus());
    assertEquals(1, f.gateway.chargeCount());
  }

  @Test
  void orderRetryDoesNotCreateAnotherOrderOrChargeAgain() {
    var f = new BackendFixture();
    f.cart(1);
    var quote = f.carts.quotedCart();
    Order first =
        f.orders.placeOrder(
            quote.quote().getId(),
            quote.cart().getRevision(),
            f.address,
            PaymentMethod.CARD,
            null,
            "same-order");
    Order second =
        f.orders.placeOrder(
            quote.quote().getId(),
            quote.cart().getRevision(),
            f.address,
            PaymentMethod.CARD,
            null,
            "same-order");
    assertEquals(first.getId(), second.getId());
    assertEquals(1, f.gateway.chargeCount());
    assertEquals(1, f.tx.read(() -> f.orderRows.findAll().size()));
  }
}

package group3.application.cart;

import group3.support.fixture.BackendFixture;
import group3.domain.cart.Cart;
import group3.shared.exception.ConflictException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng CartIdempotency; mỗi test có bộ dữ liệu độc lập. */
class CartIdempotencyTests {
  @Test
  void cartRetryReturnsOriginalReceiptBeforeCheckingCurrentRevision() {
    var f = new BackendFixture();
    Cart first = f.carts.setQuantity(f.sku, 1, 0, "first");
    f.carts.setQuantity(f.sku, 2, first.getRevision(), "second");
    Cart replay = f.carts.setQuantity(f.sku, 1, 0, "first");
    assertEquals(first.getRevision(), replay.getRevision());
    assertEquals(1, replay.getTotalQuantity());
    assertEquals(2, f.carts.viewCart().getTotalQuantity());
    assertThrows(ConflictException.class, () -> f.carts.setQuantity(f.sku, 3, 0, "first"));
    assertThrows(ConflictException.class, () -> f.carts.setQuantity(f.sku, 3, 0, "third"));
  }
}

package group3.application.cart;

import group3.support.fixture.BackendFixture;
import group3.domain.cart.Cart;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Thêm, sửa, xóa và tính tiền giỏ; kiểm tra tồn kho và giới hạn số lượng. */
class CartTests {
  @Test
  void setQuantityIsAbsoluteAndRemovalUpdatesRevision() {
    var f = new BackendFixture();
    Cart first = f.cart(2);
    assertEquals(Money.of(200000), first.getTotal());
    Cart second = f.cart(3);
    assertEquals(3, second.getTotalQuantity());
    Cart unchanged = f.cart(3);
    assertEquals(second.getRevision(), unchanged.getRevision());
    Cart empty = f.carts.removeFromCart(f.sku, second.getRevision(), "remove");
    assertTrue(empty.isEmpty());
    assertEquals(second.getRevision() + 1, empty.getRevision());
  }

  @Test
  void invalidQuantitiesLeaveCartUnchanged() {
    var f = new BackendFixture();
    f.cart(2);
    assertThrows(ValidationException.class, () -> f.cart(0));
    assertThrows(BusinessRuleException.class, () -> f.cart(11));
    assertThrows(BusinessRuleException.class, () -> f.cart(100));
    assertEquals(2, f.carts.viewCart().getTotalQuantity());
    assertThrows(UnsupportedOperationException.class, () -> f.carts.viewCart().getItems().clear());
  }
}

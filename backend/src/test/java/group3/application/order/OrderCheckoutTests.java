package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Checkout chốt giá, tính phí, giữ hàng và chỉ xóa phần giỏ đã mua. */
class OrderCheckoutTests {
  @Test
  void codCheckoutReservesStockAndKeepsPaymentUnpaidUntilDelivery() {
    var f = new BackendFixture();
    f.cart(2);
    var order = f.place(PaymentMethod.COD);
    assertEquals(OrderStatus.CONFIRMED, order.getStatus());
    assertEquals(PaymentStatus.UNPAID, order.getPayment().getStatus());
    assertEquals(Money.of(230000), order.getTotal());
    assertEquals(8, f.stock());
    assertTrue(f.carts.viewCart().isEmpty());
    assertThrows(UnsupportedOperationException.class, () -> order.getItems().clear());
  }

  @Test
  void shippingIsFreeAtThresholdAndEmptyCheckoutFails() {
    var f = new BackendFixture();
    assertThrows(BusinessRuleException.class, () -> f.place(PaymentMethod.COD));
    f.cart(5);
    assertEquals(Money.ZERO, f.place(PaymentMethod.COD).getShippingFee());
  }

  @Test
  void serviceRejectsMissingAddressMethodQuoteAndNegativeRevisionAsValidationErrors() {
    var f = new BackendFixture();
    assertThrows(ValidationException.class, () -> f.orders.placeOrder("q", 0, null, PaymentMethod.COD, null, "k"));
    assertThrows(ValidationException.class, () -> f.orders.placeOrder("q", 0, f.address, null, null, "k"));
    assertThrows(ValidationException.class, () -> f.orders.placeOrder(null, 0, f.address, PaymentMethod.COD, null, "k"));
    assertThrows(ValidationException.class, () -> f.orders.placeOrder("q", -1, f.address, PaymentMethod.COD, null, "k"));
  }
}

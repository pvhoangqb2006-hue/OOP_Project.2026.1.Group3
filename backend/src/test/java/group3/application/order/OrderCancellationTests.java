package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Hủy COD/trả trước, chống hủy lặp và bảo vệ chủ sở hữu đơn. */
class OrderCancellationTests {
  @Test
  void paidOrderIsRefundedAndStockIsReturnedOnlyOnce() {
    var f = new BackendFixture();
    f.cart(2);
    var order = f.place(PaymentMethod.CARD);
    f.orders.cancelOrder(order.getId());
    f.orders.cancelOrder(order.getId());
    var cancelled = f.orders.viewOrderDetails(order.getId());
    assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());
    assertEquals(PaymentStatus.REFUNDED, cancelled.getPayment().getStatus());
    assertEquals(10, f.stock());
    assertEquals(0, f.currentProduct().getSoldCount());
  }

  @Test
  void cannotCancelShippingOrderOrReadAnotherCustomersOrder() {
    var f = new BackendFixture();
    f.cart(1);
    var order = f.place(PaymentMethod.COD);
    f.identity.set(f.staff);
    f.orders.createShipment(order.getId());
    f.identity.set(f.customer);
    assertThrows(ConflictException.class, () -> f.orders.cancelOrder(order.getId()));
    var other = f.accounts.register("other@example.test", "password", "Other", "0901000004");
    f.identity.set(other.getId());
    assertThrows(NotFoundException.class, () -> f.orders.viewOrderDetails(order.getId()));
    assertThrows(NotFoundException.class, () -> f.orders.cancelOrder(order.getId()));
  }
}

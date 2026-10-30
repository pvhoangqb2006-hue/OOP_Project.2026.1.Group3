package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Giao hàng chỉ cho nhân viên; COD ghi nhận thu tiền lúc giao xong. */
class ShippingTests {
  @Test
  void staffShipsAndDeliversCodOrder() {
    var f = new BackendFixture();
    f.cart(1);
    var order = f.place(PaymentMethod.COD);
    assertThrows(AccessDeniedException.class, () -> f.orders.createShipment(order.getId()));
    f.identity.set(f.staff);
    assertThrows(ConflictException.class, () -> f.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED));
    var shipment = f.orders.createShipment(order.getId());
    assertTrue(shipment.getTrackingNumber().startsWith("DEMO-"));
    f.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED);
    f.identity.set(f.customer);
    var delivered = f.orders.viewOrderDetails(order.getId());
    assertEquals(OrderStatus.DELIVERED, delivered.getStatus());
    assertEquals(PaymentStatus.PAID, delivered.getPayment().getStatus());
  }
}

package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Phân trang đơn hàng theo con trỏ, mới nhất trước, cho khách hàng và nhân viên. */
class OrderPaginationTests {
  @Test
  void customerPagesThroughOwnOrdersNewestFirstWithoutRepeats() {
    var f = new BackendFixture();
    List<String> placed = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      f.cart(1);
      placed.add(f.place(PaymentMethod.COD).getId());
      f.clock.advance(Duration.ofMinutes(1));
    }
    var first = f.orders.viewOrders(null, 2);
    assertEquals(List.of(placed.get(2), placed.get(1)), first.items().stream().map(Order::getId).toList());
    assertNotNull(first.nextCursor());
    f.cart(1);
    String newest = f.place(PaymentMethod.COD).getId();
    var second = f.orders.viewOrders(first.nextCursor(), 2);
    assertEquals(List.of(placed.get(0)), second.items().stream().map(Order::getId).toList());
    assertNull(second.nextCursor());
    assertEquals(newest, f.orders.viewOrders(null, 1).items().getFirst().getId());
    assertThrows(ConflictException.class, () -> f.orders.viewOrders(first.nextCursor(), 3));
    assertThrows(ValidationException.class, () -> f.orders.viewOrders("%%%", 2));
    assertThrows(ValidationException.class, () -> f.orders.viewOrders(null, 0));
  }

  @Test
  void staffFiltersByStatusAndCustomersCannotUseStaffListing() {
    var f = new BackendFixture();
    f.cart(1);
    var shipped = f.place(PaymentMethod.COD);
    f.cart(1);
    f.place(PaymentMethod.COD);
    assertThrows(AccessDeniedException.class, () -> f.orders.viewAllOrders(null, 10, null));
    f.identity.set(f.staff);
    f.orders.createShipment(shipped.getId());
    assertEquals(2, f.orders.viewAllOrders(null, 10, null).items().size());
    var shipping = f.orders.viewAllOrders(null, 10, OrderStatus.SHIPPING);
    assertEquals(List.of(shipped.getId()), shipping.items().stream().map(Order::getId).toList());
    var confirmed = f.orders.viewAllOrders(null, 1, OrderStatus.CONFIRMED);
    assertNull(confirmed.nextCursor());
    var all = f.orders.viewAllOrders(null, 1, null);
    assertThrows(
        ConflictException.class,
        () -> f.orders.viewAllOrders(all.nextCursor(), 1, OrderStatus.CONFIRMED));
  }
}

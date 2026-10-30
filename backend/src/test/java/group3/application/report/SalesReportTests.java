package group3.application.report;

import group3.support.fixture.BackendFixture;
import group3.domain.cart.Cart;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng SalesReport; mỗi test có bộ dữ liệu độc lập. */
class SalesReportTests {
  @Test
  void reportsSeparateUnpaidCancelledPaidAndRefundedOrders() {
    var f = new BackendFixture();
    f.cart(1);
    f.place(PaymentMethod.COD); // Chưa giao, chưa trả tiền: không cộng doanh thu.
    f.cart(1);
    var cancelled = f.place(PaymentMethod.COD);
    f.orders.cancelOrder(cancelled.getId());
    f.cart(1);
    var paid = f.place(PaymentMethod.CARD);
    f.identity.set(f.staff);
    f.orders.createShipment(paid.getId());
    f.orders.updateOrderStatus(paid.getId(), OrderStatus.DELIVERED);
    f.identity.set(f.customer);
    var request = f.refunds.requestRefund(paid.getId(), "Return");
    f.identity.set(f.manager);
    f.refunds.approveRefund(request.getId(), "Approved");
    var date = LocalDate.of(2026, 10, 21);
    var report = f.reports.viewReport(date, date);
    assertEquals(3, report.totalOrders());
    assertEquals(1, report.cancelledOrders());
    assertEquals(Money.ZERO, report.revenue());
    assertEquals(Money.of(130000), report.refundedAmount());
    assertTrue(report.bestSellers().isEmpty());
    assertThrows(ValidationException.class, () -> f.reports.viewReport(date.plusDays(1), date));
  }

  @Test
  void bestsellerGroupsByArticleIdEvenWhenNamesMatch() {
    var f = new BackendFixture();
    String other = f.addProduct("Product A", "Other Brand");
    String otherSku = f.tx.read(() -> f.products.getById(other).getVariants().getFirst().getId());
    f.cart(2);
    Cart cart = f.carts.viewCart();
    f.carts.setQuantity(otherSku, 2, cart.getRevision(), "other");
    f.place(PaymentMethod.CARD);
    f.identity.set(f.manager);
    var report = f.reports.viewReport(LocalDate.of(2026, 10, 21), LocalDate.of(2026, 10, 21));
    assertEquals(2, report.bestSellers().size());
    assertTrue(report.bestSellers().values().stream().allMatch(v -> v.quantity() == 2));
  }
}

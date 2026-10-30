package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.domain.promotion.FixedVoucher;
import group3.domain.promotion.Voucher;
import group3.shared.exception.BusinessRuleException;
import group3.shared.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng Payment; mỗi test có bộ dữ liệu độc lập. */
class PaymentTests {
  @Test
  void declinedPaymentReleasesInventoryAndVoucherWithoutClearingCart() {
    var f = new BackendFixture();
    f.cart(2);
    Voucher voucher =
        new FixedVoucher("TEST", Money.ZERO, LocalDate.of(2026, 10, 22), 2, Money.of(5000));
    f.tx.run(() -> f.vouchers.insert(voucher));
    f.gateway.setAvailable(false);
    Order order = f.place(f.orders, PaymentMethod.CARD, "decline", "TEST");
    assertEquals(PaymentStatus.FAILED, order.getPayment().getStatus());
    assertEquals(10, f.stock());
    assertEquals(2, f.carts.viewCart().getTotalQuantity());
    assertEquals(0, f.currentProduct().getSoldCount());
    assertEquals(2, f.tx.read(() -> f.vouchers.getById(voucher.getId()).getRemainingUses()));
    f.gateway.setAvailable(true);
    assertTrue(f.orders.processPayment(order.getId()));
    assertEquals(8, f.stock());
    assertEquals(0, f.carts.viewCart().getTotalQuantity());
    assertEquals(1, f.gateway.chargeCount());
  }

  @Test
  void domainCannotConfirmAnUnpaidOnlineOrder() {
    var f = new BackendFixture();
    f.cart(1);
    f.gateway.setAvailable(false);
    Order order = f.place(PaymentMethod.CARD);
    assertThrows(BusinessRuleException.class, order::confirm);
    assertEquals(OrderStatus.PENDING, order.getStatus());
  }
}

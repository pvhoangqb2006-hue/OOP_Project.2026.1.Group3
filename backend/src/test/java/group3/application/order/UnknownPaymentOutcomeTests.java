package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.application.port.payment.PaymentGateway;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Timeout không có nghĩa là bị từ chối; giữ trạng thái để tránh thu hai lần. */
class UnknownPaymentOutcomeTests {
  @Test
  void unknownChargeOutcomeKeepsReservationAndPreventsNewPaymentAttempt() {
    var f = new BackendFixture();
    f.cart(1);
    var calls = new AtomicInteger();
    PaymentGateway uncertain = new PaymentGateway() {
      @Override
      public String charge(Money amount, PaymentMethod method, String key) {
        calls.incrementAndGet();
        throw new IllegalStateException("Provider timeout; outcome unknown");
      }

      @Override
      public void refund(String transactionId, Money amount, String key) {
        throw new IllegalStateException("Provider timeout; outcome unknown");
      }
    };
    var service = f.orderService(f.orderRows, uncertain);
    assertThrows(IllegalStateException.class, () -> f.place(service, PaymentMethod.CARD, "uncertain", null));
    var pending = service.viewOrders().getFirst();
    assertEquals(PaymentStatus.PROCESSING, pending.getPayment().getStatus());
    assertEquals(9, f.stock());
    assertEquals(1, f.carts.viewCart().getTotalQuantity());
    assertThrows(ConflictException.class, () -> service.processPayment(pending.getId()));
    assertThrows(ConflictException.class, () -> service.cancelOrder(pending.getId()));
    assertEquals(1, calls.get());
  }
}

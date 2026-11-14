package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.application.port.payment.PaymentGateway;
import group3.domain.order.Order;
import group3.domain.order.PaymentMethod;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng ConcurrentPayment; mỗi test có bộ dữ liệu độc lập. */
class ConcurrentPaymentTests {
  @Test
  void concurrentPaymentClaimsOnlyOneAttemptAndCallsGatewayOutsideTransaction() throws Exception {
    var f = new BackendFixture();
    f.cart(1);
    f.gateway.setAvailable(false);
    Order pending = f.place(PaymentMethod.CARD);
    CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
    AtomicInteger charges = new AtomicInteger();
    PaymentGateway blocking =
        new PaymentGateway() {
          public String charge(Money amount, PaymentMethod method, String key) {
            charges.incrementAndGet();
            entered.countDown();
            try {
              if (!release.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
            } catch (InterruptedException e) {
              throw new RuntimeException(e);
            }
            return "demo-transaction";
          }

          public void refund(String transaction, Money amount, String key) {}
        };
    var service = f.orderService(f.orderRows, blocking);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      Future<Boolean> first =
          executor.submit(
              () -> {
                f.identity.set(f.customer);
                return service.processPayment(pending.getId());
              });
      assertTrue(entered.await(5, TimeUnit.SECONDS));
      Future<Throwable> second =
          executor.submit(
              () -> {
                f.identity.set(f.customer);
                try {
                  service.processPayment(pending.getId());
                  return null;
                } catch (Throwable e) {
                  return e;
                }
              });
      // This returns while the gateway is blocked, proving no unit-of-work lock spans the external
      // call.
      assertInstanceOf(ConflictException.class, second.get(3, TimeUnit.SECONDS));
      var duplicateCheckout = assertThrows(ConflictException.class,
          () -> f.place(service, PaymentMethod.CARD, "new-checkout", null));
      assertEquals("OPERATION_IN_PROGRESS", duplicateCheckout.getMessage());
      release.countDown();
      assertTrue(first.get(5, TimeUnit.SECONDS));
      assertEquals(1, charges.get());
    } finally {
      release.countDown();
      executor.shutdownNow();
    }
  }
}

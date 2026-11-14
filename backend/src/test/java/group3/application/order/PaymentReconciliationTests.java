package group3.application.order;

import group3.support.fixture.BackendFixture;
import group3.application.port.payment.PaymentGateway;
import group3.application.port.payment.PaymentLookup;
import group3.domain.approval.RequestStatus;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.domain.tracking.EventType;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Đối soát tự động các lần thu/hoàn tiền mà cổng thanh toán chưa trả kết quả rõ ràng. */
class PaymentReconciliationTests {
  private static PaymentGateway silent(PaymentLookup.Outcome outcome) {
    return new PaymentGateway() {
      @Override
      public String charge(Money amount, PaymentMethod method, String key) {
        throw new IllegalStateException("Provider timeout; outcome unknown");
      }

      @Override
      public void refund(String transactionId, Money amount, String key) {
        throw new IllegalStateException("Provider timeout; outcome unknown");
      }

      @Override
      public PaymentLookup lookupCharge(String key) {
        return PaymentLookup.of(outcome);
      }
    };
  }

  private static Order current(BackendFixture f, String id) {
    return f.tx.read(() -> f.orderRows.getById(id));
  }

  @Test
  void lostChargeResponseIsConfirmedAfterGracePeriod() {
    var f = new BackendFixture();
    f.cart(1);
    var cart = f.carts.quotedCart();
    String quote = cart.quote().getId();
    long revision = cart.cart().getRevision();
    f.gateway.setResponseLost(true);
    assertThrows(IllegalStateException.class, () ->
        f.orders.placeOrder(quote, revision, f.address, PaymentMethod.CARD, null, "lost"));
    f.gateway.setResponseLost(false);
    String id = f.orders.viewOrders().getFirst().getId();
    assertEquals(PaymentStatus.PROCESSING, current(f, id).getPayment().getStatus());
    var duplicate = assertThrows(ConflictException.class, () ->
        f.orders.placeOrder(quote, revision, f.address, PaymentMethod.CARD, null, "new-key"));
    assertEquals("OPERATION_IN_PROGRESS", duplicate.getMessage());
    var newQuote = f.carts.quotedCart().quote().getId();
    assertThrows(ConflictException.class, () ->
        f.orders.placeOrder(newQuote, revision, f.address, PaymentMethod.COD, null, "new-quote"));
    assertEquals(0, f.reconciliation.reconcileAll().checked());
    f.clock.advance(Duration.ofMinutes(3));
    var report = f.reconciliation.reconcileAll();
    assertEquals(1, report.confirmed());
    Order order = current(f, id);
    assertEquals(OrderStatus.CONFIRMED, order.getStatus());
    assertEquals(PaymentStatus.PAID, order.getPayment().getStatus());
    assertTrue(order.getPayment().getTransactionId().startsWith("DEMO-"));
    assertEquals(0, f.carts.viewCart().getTotalQuantity());
    assertTrue(
        f.tx.read(() -> f.events.findAll().stream().anyMatch(e -> e.getType() == EventType.PURCHASE)));
    assertEquals(0, f.reconciliation.reconcileAll().checked());
    var replay = f.orders.placeOrder(quote, revision, f.address, PaymentMethod.CARD, null, "lost");
    assertEquals(id, replay.getId());
    assertEquals(OrderStatus.CONFIRMED, replay.getStatus());
    assertEquals(1, f.gateway.chargeCount());
    assertEquals(1, f.orders.viewOrders().size());
    f.orders.cancelOrder(id);
    assertEquals(OrderStatus.CONFIRMED,
        f.orders.placeOrder(quote, revision, f.address, PaymentMethod.CARD, null, "lost").getStatus());
  }

  @Test
  void chargeThatNeverReachedProviderIsFailedAndCanBeRetried() {
    var f = new BackendFixture();
    f.cart(1);
    var silent = silent(PaymentLookup.Outcome.NOT_FOUND);
    var service = f.orderService(f.orderRows, silent);
    var cart = f.carts.quotedCart();
    String quote = cart.quote().getId();
    long revision = cart.cart().getRevision();
    assertThrows(IllegalStateException.class, () ->
        service.placeOrder(quote, revision, f.address, PaymentMethod.CARD, null, "lost"));
    String id = service.viewOrders().getFirst().getId();
    assertEquals(9, f.stock());
    f.clock.advance(Duration.ofMinutes(3));
    assertEquals(1, f.reconciliation(silent, Duration.ofMinutes(2)).reconcileAll().failed());
    assertEquals(PaymentStatus.FAILED, current(f, id).getPayment().getStatus());
    assertEquals(PaymentStatus.FAILED,
        service.placeOrder(quote, revision, f.address, PaymentMethod.CARD, null, "lost")
            .getPayment().getStatus());
    assertEquals(10, f.stock());
    assertTrue(f.orders.processPayment(id));
    assertEquals(OrderStatus.CONFIRMED, current(f, id).getStatus());
    assertEquals(PaymentStatus.FAILED,
        service.placeOrder(quote, revision, f.address, PaymentMethod.CARD, null, "lost")
            .getPayment().getStatus());
  }

  @Test
  void unknownOutcomeStaysUntouched() {
    var f = new BackendFixture();
    f.cart(1);
    var silent = silent(PaymentLookup.Outcome.UNKNOWN);
    assertThrows(
        IllegalStateException.class,
        () -> f.place(f.orderService(f.orderRows, silent), PaymentMethod.E_WALLET, "lost", null));
    f.clock.advance(Duration.ofMinutes(5));
    var report = f.reconciliation(silent, Duration.ofMinutes(2)).reconcileAll();
    assertEquals(1, report.unresolved());
    assertEquals(PaymentStatus.PROCESSING, f.orders.viewOrders().getFirst().getPayment().getStatus());
    assertEquals(9, f.stock());
  }

  @Test
  void lostCancellationRefundIsCompleted() {
    var f = new BackendFixture();
    f.cart(1);
    Order order = f.place(PaymentMethod.CARD);
    f.gateway.setResponseLost(true);
    assertThrows(IllegalStateException.class, () -> f.orders.cancelOrder(order.getId()));
    f.gateway.setResponseLost(false);
    assertEquals(PaymentStatus.REFUNDING, current(f, order.getId()).getPayment().getStatus());
    f.clock.advance(Duration.ofMinutes(3));
    assertEquals(1, f.reconciliation.reconcileAll().refunded());
    Order cancelled = current(f, order.getId());
    assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());
    assertEquals(PaymentStatus.REFUNDED, cancelled.getPayment().getStatus());
    assertEquals(10, f.stock());
  }

  @Test
  void lostRefundApprovalKeepsReviewerAndCompletesRequest() {
    var f = new BackendFixture();
    f.cart(1);
    Order order = f.place(PaymentMethod.CARD);
    f.identity.set(f.staff);
    f.orders.createShipment(order.getId());
    f.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED);
    f.identity.set(f.customer);
    var request = f.refunds.requestRefund(order.getId(), "Wrong size");
    f.identity.set(f.manager);
    f.gateway.setResponseLost(true);
    assertThrows(IllegalStateException.class, () -> f.refunds.approveRefund(request.getId(), "Approved"));
    f.gateway.setResponseLost(false);
    assertEquals(RequestStatus.PENDING, f.refunds.viewRefundRequests().getFirst().getStatus());
    f.clock.advance(Duration.ofMinutes(3));
    assertEquals(1, f.reconciliation.reconcileNow().refunded());
    var approved = f.refunds.viewRefundRequests().getFirst();
    assertEquals(RequestStatus.APPROVED, approved.getStatus());
    assertEquals(f.manager, approved.getReviewerId());
    assertEquals("Approved", approved.getNote());
    assertEquals(OrderStatus.REFUNDED, current(f, order.getId()).getStatus());
    assertEquals(10, f.stock());
    f.identity.set(f.customer);
    assertThrows(AccessDeniedException.class, f.reconciliation::reconcileNow);
  }
}

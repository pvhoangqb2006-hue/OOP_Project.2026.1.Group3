package group3.application.refund;

import group3.support.fixture.BackendFixture;
import group3.application.port.persistence.Repository;
import group3.application.refund.RefundService;
import group3.domain.approval.RequestStatus;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.domain.refund.RefundRequest;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.PaymentDeclinedException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng Refund; mỗi test có bộ dữ liệu độc lập. */
class RefundTests {
  @Test
  void definiteRefundDeclineKeepsRequestPendingAndCanBeRetried() {
    var f = new BackendFixture();
    f.cart(1);
    Order order = f.place(PaymentMethod.CARD);
    f.identity.set(f.staff);
    f.orders.createShipment(order.getId());
    f.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED);
    f.identity.set(f.customer);
    var request = f.refunds.requestRefund(order.getId(), "Return");
    f.identity.set(f.manager);
    f.gateway.setAvailable(false);
    assertThrows(PaymentDeclinedException.class, () -> f.refunds.approveRefund(request.getId(), "Retry later"));
    assertEquals(PaymentStatus.PAID, f.tx.read(() -> f.orderRows.getById(order.getId()).getPayment().getStatus()));
    assertEquals(RequestStatus.PENDING, f.refunds.viewRefundRequests().getFirst().getStatus());
    assertEquals(9, f.stock());
    f.gateway.setAvailable(true);
    f.refunds.approveRefund(request.getId(), "Done");
    assertEquals(10, f.stock());
  }

  @Test
  void rejectedRefundCanBeRequestedAgainAndCodRefundDoesNotCallOnlineGateway() {
    var f = new BackendFixture();
    f.cart(1);
    Order order = f.place(PaymentMethod.COD);
    assertThrows(BusinessRuleException.class, () -> f.refunds.requestRefund(order.getId(), "Too early"));
    f.identity.set(f.staff);
    f.orders.createShipment(order.getId());
    f.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED);
    f.identity.set(f.customer);
    var first = f.refunds.requestRefund(order.getId(), "Reason");
    assertThrows(ConflictException.class, () -> f.refunds.requestRefund(order.getId(), "Duplicate"));
    assertThrows(AccessDeniedException.class, () -> f.refunds.approveRefund(first.getId(), "Forbidden"));
    f.identity.set(f.manager);
    f.refunds.rejectRefund(first.getId(), "Need evidence");
    assertEquals(RequestStatus.REJECTED, f.refunds.viewRefundRequests().getFirst().getStatus());
    f.identity.set(f.customer);
    var second = f.refunds.requestRefund(order.getId(), "New evidence");
    f.gateway.setAvailable(false);
    f.identity.set(f.manager);
    f.refunds.approveRefund(second.getId(), "Approved");
    assertEquals(10, f.stock());
    assertEquals(0, f.gateway.chargeCount());
  }

  @Test
  void refundIsAppliedOnceAndReturnsInventory() {
    var f = new BackendFixture();
    f.cart(1);
    Order order = f.place(PaymentMethod.CARD);
    f.identity.set(f.staff);
    f.orders.createShipment(order.getId());
    f.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED);
    f.identity.set(f.customer);
    Repository<RefundRequest> rows =
        new group3.infrastructure.persistence.memory.InMemoryRepository<>(f.tx, "refunds");
    RefundService service = new RefundService(rows, f.orderRows, f.gateway, f.tx, f.access);
    var request = service.requestRefund(order.getId(), "Reason");
    f.identity.set(f.manager);
    service.approveRefund(request.getId(), "Approved");
    assertEquals(10, f.stock());
    assertEquals(
        OrderStatus.REFUNDED, f.tx.read(() -> f.orderRows.getById(order.getId()).getStatus()));
    assertThrows(ConflictException.class, () -> service.approveRefund(request.getId(), "Again"));
  }
}

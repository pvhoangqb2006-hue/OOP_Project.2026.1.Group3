package group3;

import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.Repository;
import group3.application.refund.RefundService;
import group3.domain.account.AccountStatus;
import group3.domain.account.Customer;
import group3.domain.account.Staff;
import group3.domain.account.User;
import group3.domain.approval.RequestStatus;
import group3.domain.cart.Cart;
import group3.domain.catalog.Product;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.domain.promotion.FixedVoucher;
import group3.domain.promotion.Voucher;
import group3.domain.refund.RefundRequest;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommerceRegressionTests {
  @Test
  void orderRetryKeepsOriginalResponseAfterTheResourceChanges() {
    var f = new BackendFixture();
    f.cart(1);
    var quoted = f.carts.quotedCart();
    Order first =
        f.orders.placeOrder(
            quoted.quote().getId(),
            quoted.cart().getRevision(),
            f.address,
            PaymentMethod.CARD,
            null,
            "original-response");
    f.orders.cancelOrder(first.getId());
    Order replay =
        f.orders.placeOrder(
            quoted.quote().getId(),
            quoted.cart().getRevision(),
            f.address,
            PaymentMethod.CARD,
            null,
            "original-response");
    assertEquals(OrderStatus.CONFIRMED, replay.getStatus());
    assertEquals(OrderStatus.CANCELLED, f.orders.viewOrderDetails(first.getId()).getStatus());
    assertEquals(1, f.gateway.chargeCount());
  }

  @Test
  void expiredOrForeignQuoteCannotAuthorizeCheckout() {
    var f = new BackendFixture();
    f.cart(1);
    var quote = f.carts.quotedCart();
    Customer customer = (Customer) f.tx.read(() -> f.users.getById(f.customer));
    ConflictException expired =
        assertThrows(
            ConflictException.class,
            () ->
                quote
                    .quote()
                    .verify(
                        customer,
                        quote.cart().getRevision(),
                        f.clock.instant().plus(Duration.ofMinutes(10))));
    assertEquals("QUOTE_EXPIRED", expired.getMessage());
    Customer other = f.accounts.register("other@example.test", "password", "Other", "0901000004");
    ConflictException foreign =
        assertThrows(
            ConflictException.class,
            () -> quote.quote().verify(other, quote.cart().getRevision(), f.clock.instant()));
    assertEquals("QUOTE_OWNER_MISMATCH", foreign.getMessage());
  }

  @Test
  void persistenceFailureRollsBackCheckoutStockCartVoucherAndReceipt() {
    var f = new BackendFixture();
    f.cart(2);
    Voucher voucher =
        new FixedVoucher("TEST", Money.ZERO, LocalDate.of(2026, 10, 22), 2, Money.of(5000));
    f.tx.run(() -> f.vouchers.insert(voucher));
    Repository<Order> broken =
        new Repository<>() {
          public void insert(Order value) {
            throw new IllegalStateException("storage failure");
          }

          public void save(Order value) {
            throw new IllegalStateException();
          }

          public Optional<Order> findById(String id) {
            return Optional.empty();
          }

          public List<Order> findAll() {
            return List.of();
          }

          public void delete(Order value) {}
        };
    assertThrows(
        IllegalStateException.class,
        () -> f.place(f.orderService(broken, f.gateway), PaymentMethod.COD, "failed-save", "TEST"));
    assertEquals(10, f.stock());
    assertEquals(2, f.carts.viewCart().getTotalQuantity());
    assertEquals(2, f.tx.read(() -> f.vouchers.getById(voucher.getId()).getRemainingUses()));
    assertTrue(f.tx.read(() -> f.orderRows.findAll().isEmpty()));
    assertTrue(
        f.tx.read(() -> f.receipts.findAll().stream().noneMatch(r -> r.result() instanceof Order)));
  }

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
      release.countDown();
      assertTrue(first.get(5, TimeUnit.SECONDS));
      assertEquals(1, charges.get());
    } finally {
      release.countDown();
      executor.shutdownNow();
    }
  }

  @Test
  void deletedAccountCannotBeRecreatedByOldSessionOrRepositoryUpdate() {
    var f = new BackendFixture();
    User stale = f.tx.read(() -> f.users.getById(f.customer));
    f.identity.set(f.manager);
    f.userService.deleteUser(f.customer);
    f.identity.set(f.customer);
    assertThrows(AccessDeniedException.class, () -> f.carts.viewCart());
    assertThrows(AccessDeniedException.class, () -> f.accounts.viewProfile());
    assertEquals(AccountStatus.DELETED, f.tx.read(() -> f.users.getById(f.customer).getStatus()));
    f.tx.run(() -> f.users.delete(stale));
    assertThrows(NotFoundException.class, () -> f.tx.run(() -> f.users.save(stale)));
  }

  @Test
  void noIdentityAndUnregisteredIdentityCannotUsePrivilegedServices() {
    var f = new BackendFixture();
    f.identity.remove();
    assertThrows(AccessDeniedException.class, () -> f.carts.viewCart());
    f.identity.set(UUID.randomUUID().toString());
    assertThrows(
        AccessDeniedException.class,
        () -> f.userService.addStaff("new@example.test", "password", "New", "0901000004", "Staff"));
    f.identity.set(f.customer);
    assertThrows(AccessDeniedException.class, () -> f.approvals.pending());
  }

  @Test
  void changedPriceRequiresNewQuoteAndDoesNotChargeOrConsumeCart() {
    var f = new BackendFixture();
    f.cart(1);
    var quote = f.carts.quotedCart();
    f.identity.set(f.manager);
    var change = f.management.managePrice(f.product, Money.of(200000));
    f.approvals.approve(change.getId());
    f.identity.set(f.customer);
    ConflictException error =
        assertThrows(
            ConflictException.class,
            () ->
                f.orders.placeOrder(
                    quote.quote().getId(),
                    quote.cart().getRevision(),
                    f.address,
                    PaymentMethod.CARD,
                    null,
                    "price-change"));
    assertEquals("PRICE_CHANGED", error.getMessage());
    assertEquals(0, f.gateway.chargeCount());
    assertEquals(1, f.carts.viewCart().getTotalQuantity());
    assertEquals(10, f.stock());
  }

  @Test
  void staleStockApprovalCannotOverwriteACompletedSale() {
    var f = new BackendFixture();
    f.identity.set(f.manager);
    var change = f.inventory.updateStock(f.product, f.sku, 10);
    f.identity.set(f.customer);
    f.cart(2);
    f.place(PaymentMethod.COD);
    f.identity.set(f.manager);
    assertThrows(ConflictException.class, () -> f.approvals.approve(change.getId()));
    assertEquals(8, f.stock());
    assertEquals(
        RequestStatus.PENDING, f.tx.read(() -> f.changes.getById(change.getId()).getStatus()));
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

  @Test
  void cancelledAndUnpaidOrdersDoNotCreateBoughtTogetherSignals() {
    var f = new BackendFixture();
    String other = f.addProduct("Other", "Other Brand");
    String otherSku = f.tx.read(() -> f.products.getById(other).getVariants().getFirst().getId());
    f.cart(1);
    Cart current = f.carts.viewCart();
    f.carts.setQuantity(otherSku, 1, current.getRevision(), "other-cart");
    Order order = f.place(PaymentMethod.COD);
    f.orders.cancelOrder(order.getId());
    assertTrue(f.catalog.viewRelatedProducts(f.product).isEmpty());
    assertEquals(10, f.stock());
  }

  @Test
  void moneyRemainsExactBeyondLongRangeAndRejectsMixedCurrency() {
    assertEquals(
        new BigDecimal("18446744073709551620.00"),
        Money.of(4611686018427387905L).times(4).amount());
    assertThrows(
        ValidationException.class, () -> Money.of(1).plus(new Money(BigDecimal.ONE, "USD")));
  }

  @Test
  void failedStaffUpdateLeavesAllOriginalFieldsUntouched() {
    var f = new BackendFixture();
    f.identity.set(f.manager);
    assertThrows(
        ValidationException.class,
        () -> f.userService.updateStaff(f.staff, "Changed", "0901000002", " "));
    assertEquals("Staff", f.tx.read(() -> f.users.getById(f.staff).getFullName()));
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

  @Test
  void cartRetryReturnsOriginalReceiptBeforeCheckingCurrentRevision() {
    var f = new BackendFixture();
    Cart first = f.carts.setQuantity(f.sku, 1, 0, "first");
    f.carts.setQuantity(f.sku, 2, first.getRevision(), "second");
    Cart replay = f.carts.setQuantity(f.sku, 1, 0, "first");
    assertEquals(first.getRevision(), replay.getRevision());
    assertEquals(1, replay.getTotalQuantity());
    assertEquals(2, f.carts.viewCart().getTotalQuantity());
    assertThrows(ConflictException.class, () -> f.carts.setQuantity(f.sku, 3, 0, "first"));
    assertThrows(ConflictException.class, () -> f.carts.setQuantity(f.sku, 3, 0, "third"));
  }

  @Test
  void returnedDomainObjectsCannotModifyCommittedState() {
    var f = new BackendFixture();
    f.cart(1);
    Cart leaked = f.carts.viewCart();
    leaked.updateQuantity(leaked.getItems().getFirst().getVariant(), 3);
    assertEquals(1, f.carts.viewCart().getTotalQuantity());
  }

  @Test
  void orderRetryDoesNotCreateAnotherOrderOrChargeAgain() {
    var f = new BackendFixture();
    f.cart(1);
    var quote = f.carts.quotedCart();
    Order first =
        f.orders.placeOrder(
            quote.quote().getId(),
            quote.cart().getRevision(),
            f.address,
            PaymentMethod.CARD,
            null,
            "same-order");
    Order second =
        f.orders.placeOrder(
            quote.quote().getId(),
            quote.cart().getRevision(),
            f.address,
            PaymentMethod.CARD,
            null,
            "same-order");
    assertEquals(first.getId(), second.getId());
    assertEquals(1, f.gateway.chargeCount());
    assertEquals(1, f.tx.read(() -> f.orderRows.findAll().size()));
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

package group3.infrastructure.persistence.memory;

import group3.support.fixture.BackendFixture;
import group3.application.port.persistence.Repository;
import group3.domain.cart.Cart;
import group3.domain.order.Order;
import group3.domain.order.PaymentMethod;
import group3.domain.promotion.FixedVoucher;
import group3.domain.promotion.Voucher;
import group3.shared.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng Transaction; mỗi test có bộ dữ liệu độc lập. */
class TransactionTests {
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
  void returnedDomainObjectsCannotModifyCommittedState() {
    var f = new BackendFixture();
    f.cart(1);
    Cart leaked = f.carts.viewCart();
    leaked.updateQuantity(leaked.getItems().getFirst().getVariant(), 3);
    assertEquals(1, f.carts.viewCart().getTotalQuantity());
  }
}

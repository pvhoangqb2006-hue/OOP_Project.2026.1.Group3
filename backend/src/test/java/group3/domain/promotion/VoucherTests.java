package group3.domain.promotion;

import group3.support.fixture.BackendFixture;
import group3.domain.order.PaymentMethod;
import group3.domain.promotion.FixedVoucher;
import group3.domain.promotion.PercentVoucher;
import group3.shared.exception.BusinessRuleException;
import group3.shared.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Hai loại voucher, hạn dùng, mức tối thiểu và hoàn lượt khi hủy. */
class VoucherTests {
  private final LocalDate today = LocalDate.of(2026, 10, 21);

  @Test
  void fixedAndPercentageDiscountsAreCapped() {
    var fixed = new FixedVoucher("F", Money.ZERO, today, 1, Money.of(200000));
    assertEquals(Money.of(100000), fixed.calculateDiscount(Money.of(100000), today));
    var percent = new PercentVoucher("P", Money.ZERO, today, 1, 20, Money.of(30000));
    assertEquals(Money.of(30000), percent.calculateDiscount(Money.of(200000), today));
    assertThrows(BusinessRuleException.class, () -> fixed.calculateDiscount(Money.of(100000), today.plusDays(1)));
    fixed.use();
    assertThrows(BusinessRuleException.class, fixed::use);
    assertEquals(0, fixed.getRemainingUses());
  }

  @Test
  void checkoutConsumesVoucherAndCancellationReturnsItsUse() {
    var f = new BackendFixture();
    var voucher = new FixedVoucher("TEST", Money.of(200000), today, 2, Money.of(20000));
    f.tx.run(() -> f.vouchers.insert(voucher));
    f.cart(1);
    assertThrows(BusinessRuleException.class, () -> f.place(f.orders, PaymentMethod.COD, "small", "TEST"));
    f.cart(2);
    var order = f.place(f.orders, PaymentMethod.COD, "valid", "test");
    assertEquals(Money.of(210000), order.getTotal());
    assertEquals(1, f.tx.read(() -> f.vouchers.getById(voucher.getId()).getRemainingUses()));
    f.orders.cancelOrder(order.getId());
    assertEquals(2, f.tx.read(() -> f.vouchers.getById(voucher.getId()).getRemainingUses()));
  }
}

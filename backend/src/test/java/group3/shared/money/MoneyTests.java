package group3.shared.money;

import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng Money; mỗi test có bộ dữ liệu độc lập. */
class MoneyTests {
  @Test
  void decimalArithmeticRoundsDiscountsAndRejectsNegativeOrOverpreciseValues() {
    assertEquals(new BigDecimal("1.01"), new Money(new BigDecimal("10.05"), "VND").percent(10).amount());
    assertEquals(Money.of(10), Money.of(7).plus(Money.of(3)));
    assertThrows(ValidationException.class, () -> Money.of(1).minus(Money.of(2)));
    assertThrows(ValidationException.class, () -> new Money(new BigDecimal("1.001"), "VND"));
    assertThrows(ValidationException.class, () -> Money.of(-1));
  }

  @Test
  void moneyRemainsExactBeyondLongRangeAndRejectsMixedCurrency() {
    assertEquals(
        new BigDecimal("18446744073709551620.00"),
        Money.of(4611686018427387905L).times(4).amount());
    assertThrows(
        ValidationException.class, () -> Money.of(1).plus(new Money(BigDecimal.ONE, "USD")));
  }
}

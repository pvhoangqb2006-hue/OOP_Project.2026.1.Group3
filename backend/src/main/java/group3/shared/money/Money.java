package group3.shared.money;

import group3.shared.exception.ValidationException;
import group3.shared.validation.Guard;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Exact decimal amount; currency is part of the value. */
public record Money(BigDecimal amount, String currency) implements Comparable<Money>, Serializable {
  public static final Money ZERO = of(0);

  public Money {
    Guard.notNull(amount, "Amount");
    currency = Guard.notBlank(currency, "Currency").toUpperCase(java.util.Locale.ROOT);
    if (!currency.matches("[A-Z]{3}") || amount.signum() < 0)
      throw new ValidationException("Invalid money");
    try {
      amount = amount.setScale(2, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException e) {
      throw new ValidationException("Money supports at most two decimal places");
    }
  }

  public static Money of(long amount) {
    return new Money(BigDecimal.valueOf(amount), "VND");
  }

  public Money plus(Money other) {
    sameCurrency(other);
    return new Money(amount.add(other.amount), currency);
  }

  public Money minus(Money other) {
    sameCurrency(other);
    return new Money(amount.subtract(other.amount), currency);
  }

  public Money times(int quantity) {
    if (quantity < 0) throw new ValidationException("Quantity cannot be negative");
    return new Money(amount.multiply(BigDecimal.valueOf(quantity)), currency);
  }

  public Money percent(int percent) {
    if (percent < 0 || percent > 100) throw new ValidationException("Invalid percentage");
    return new Money(
        amount
            .multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP),
        currency);
  }

  public Money min(Money other) {
    return compareTo(other) <= 0 ? this : other;
  }

  public boolean isLessThan(Money other) {
    return compareTo(other) < 0;
  }

  public boolean isZero() {
    return amount.signum() == 0;
  }

  public int compareTo(Money other) {
    sameCurrency(other);
    return amount.compareTo(other.amount);
  }

  private void sameCurrency(Money other) {
    if (!currency.equals(Guard.notNull(other, "Money").currency))
      throw new ValidationException("CURRENCY_MISMATCH");
  }

  @Override
  public String toString() {
    return amount.toPlainString() + " " + currency;
  }
}

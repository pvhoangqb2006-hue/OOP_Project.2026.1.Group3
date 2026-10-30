package group3.shared.money;

import group3.shared.exception.ValidationException;
import group3.shared.validation.Guard;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Đối tượng tiền bất biến dùng BigDecimal, kèm mã tiền tệ. Không chấp nhận số âm hoặc quá hai chữ số thập
 * phân; phép toán kiểm tra cùng tiền tệ.
 *
 * @param amount Số tiền thập phân chính xác.
 * @param currency Mã tiền tệ.
 */
public record Money(BigDecimal amount, String currency) implements Comparable<Money>, Serializable {
  // Giá trị 0 VND dùng làm điểm khởi đầu phép cộng tiền.
  public static final Money ZERO = of(0);

  /**
   * Kiểm tra số tiền không âm, chuẩn hóa mã tiền tệ 3 chữ cái và cố định hai chữ số thập phân mà không làm
   * tròn.
   */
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

  /**
   * Tạo số tiền VND từ số nguyên, kiểm tra qua constructor của record.
   */
  public static Money of(long amount) {
    return new Money(BigDecimal.valueOf(amount), "VND");
  }

  /**
   * Cộng hai số tiền cùng tiền tệ, trả một Money mới.
   */
  public Money plus(Money other) {
    sameCurrency(other);
    return new Money(amount.add(other.amount), currency);
  }

  /**
   * Trừ hai số tiền cùng tiền tệ; constructor ngăn kết quả âm.
   */
  public Money minus(Money other) {
    sameCurrency(other);
    return new Money(amount.subtract(other.amount), currency);
  }

  /**
   * Nhân số tiền với số lượng không âm, trả giá trị mới.
   */
  public Money times(int quantity) {
    if (quantity < 0) throw new ValidationException("Quantity cannot be negative");
    return new Money(amount.multiply(BigDecimal.valueOf(quantity)), currency);
  }

  /**
   * Tính tỷ lệ từ 0–100%, làm tròn hai chữ số thập phân theo HALF_UP.
   */
  public Money percent(int percent) {
    if (percent < 0 || percent > 100) throw new ValidationException("Invalid percentage");
    return new Money(
        amount
            .multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP),
        currency);
  }

  /**
   * Trả số tiền nhỏ hơn sau khi so sánh cùng tiền tệ.
   */
  public Money min(Money other) {
    return compareTo(other) <= 0 ? this : other;
  }

  /**
   * Kiểm tra số tiền nhỏ hơn giá trị cùng tiền tệ.
   */
  public boolean isLessThan(Money other) {
    return compareTo(other) < 0;
  }

  /**
   * Kiểm tra phần số tiền bằng 0.
   */
  public boolean isZero() {
    return amount.signum() == 0;
  }

  /**
   * So sánh phần giá trị sau khi kiểm tra hai số tiền cùng tiền tệ.
   */  @Override

  public int compareTo(Money other) {
    sameCurrency(other);
    return amount.compareTo(other.amount);
  }

  /**
   * Bắt buộc đối số khác null và cùng mã tiền tệ.
   */
  private void sameCurrency(Money other) {
    if (!currency.equals(Guard.notNull(other, "Money").currency))
      throw new ValidationException("CURRENCY_MISMATCH");
  }

  /**
   * Trả chuỗi thập phân thông thường kèm mã tiền tệ, không dùng dạng số mũ.
   */
  @Override
  public String toString() {
    return amount.toPlainString() + " " + currency;
  }
}

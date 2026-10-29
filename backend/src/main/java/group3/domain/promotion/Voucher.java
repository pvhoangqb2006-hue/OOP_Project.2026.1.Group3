package group3.domain.promotion;

import group3.domain.common.BaseEntity;
import group3.shared.exception.BusinessRuleException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.LocalDate;
import java.util.Locale;

public abstract class Voucher extends BaseEntity {

  private final String code;
  private final Money minOrderValue;
  private final LocalDate expiryDate;
  private int remainingUses;

  protected Voucher(String code, Money minOrderValue, LocalDate expiryDate, int remainingUses) {
    super();
    this.code = Guard.notBlank(code, "Mã voucher").toUpperCase(Locale.ROOT);
    this.minOrderValue = Guard.notNull(minOrderValue, "Giá trị đơn tối thiểu");
    this.expiryDate = Guard.notNull(expiryDate, "Ngày hết hạn");
    this.remainingUses = Guard.notNegative(remainingUses, "Số lượt sử dụng");
  }

  protected abstract Money computeDiscount(Money subtotal);

  public abstract String getDescription();

  public Money calculateDiscount(Money subtotal, LocalDate today) {
    if (today.isAfter(expiryDate)) {
      throw new BusinessRuleException("Voucher " + code + " đã hết hạn");
    }
    if (remainingUses <= 0) {
      throw new BusinessRuleException("Voucher " + code + " đã hết lượt sử dụng");
    }
    if (subtotal.isLessThan(minOrderValue)) {
      throw new BusinessRuleException(
          "Voucher " + code + " chỉ áp dụng cho đơn từ " + minOrderValue);
    }
    return computeDiscount(subtotal).min(subtotal);
  }

  public void use() {
    remainingUses--;
  }

  public void giveBack() {
    remainingUses++;
  }

  public String getCode() {
    return code;
  }

  public Money getMinOrderValue() {
    return minOrderValue;
  }

  public LocalDate getExpiryDate() {
    return expiryDate;
  }

  public int getRemainingUses() {
    return remainingUses;
  }

  @Override
  public String toString() {
    return code + ": " + getDescription();
  }
}

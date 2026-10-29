package group3.domain.promotion;

import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.LocalDate;

public class PercentVoucher extends Voucher {

  private final int percent;
  private final Money maxDiscount;

  public PercentVoucher(
      String code,
      Money minOrderValue,
      LocalDate expiryDate,
      int remainingUses,
      int percent,
      Money maxDiscount) {
    super(code, minOrderValue, expiryDate, remainingUses);
    if (percent < 1 || percent > 100) {
      throw new ValidationException("Phần trăm giảm phải từ 1 đến 100");
    }
    this.percent = percent;
    this.maxDiscount = Guard.positive(maxDiscount, "Mức giảm tối đa");
  }

  @Override
  protected Money computeDiscount(Money subtotal) {
    return subtotal.percent(percent).min(maxDiscount);
  }

  @Override
  public String getDescription() {
    return "Giảm " + percent + "%, tối đa " + maxDiscount;
  }
}

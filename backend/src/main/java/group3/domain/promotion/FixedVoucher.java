package group3.domain.promotion;

import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.LocalDate;

public class FixedVoucher extends Voucher {

  private final Money amount;

  public FixedVoucher(
      String code, Money minOrderValue, LocalDate expiryDate, int remainingUses, Money amount) {
    super(code, minOrderValue, expiryDate, remainingUses);
    this.amount = Guard.positive(amount, "Số tiền giảm");
  }

  @Override
  protected Money computeDiscount(Money subtotal) {
    return amount;
  }

  @Override
  public String getDescription() {
    return "Giảm " + amount;
  }
}

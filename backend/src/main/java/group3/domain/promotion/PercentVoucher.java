package group3.domain.promotion;

import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.LocalDate;

/**
 * Voucher giảm theo tỷ lệ phần trăm, có mức giảm tối đa để giới hạn ưu đãi.
 */
public class PercentVoucher extends Voucher {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Tỷ lệ phần trăm giảm.
  private final int percent;
  // Giới hạn số tiền giảm theo phần trăm.
  private final Money maxDiscount;

  /**
   * Khởi tạo điều kiện chung, kiểm tra tỷ lệ 1–100% và mức giảm tối đa dương.
   */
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

  /**
   * Tính tỷ lệ giảm trên tiền hàng và chặn ở mức giảm tối đa.
   */
  @Override
  protected Money computeDiscount(Money subtotal) {
    return subtotal.percent(percent).min(maxDiscount);
  }

  /**
   * Trả tỷ lệ phần trăm giảm.
   */
  public int getPercent() {
    return percent;
  }

  /**
   * Trả mức giảm tối đa.
   */
  public Money getMaxDiscount() {
    return maxDiscount;
  }

  /**
   * Tạo mô tả tỷ lệ và mức giảm tối đa.
   */
  @Override
  public String getDescription() {
    return "Giảm " + percent + "%, tối đa " + maxDiscount;
  }
}

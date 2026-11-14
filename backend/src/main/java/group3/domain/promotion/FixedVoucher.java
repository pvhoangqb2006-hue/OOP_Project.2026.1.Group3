package group3.domain.promotion;

import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.LocalDate;

/**
 * Voucher giảm một số tiền cố định; lớp cha kiểm tra điều kiện sử dụng và giới hạn mức giảm theo tiền hàng.
 */
public class FixedVoucher extends Voucher {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Số tiền thanh toán hoặc mức giảm cố định.
  private final Money amount;

  /**
   * Khởi tạo điều kiện chung và số tiền giảm cố định lớn hơn 0.
   */
  public FixedVoucher(
      String code, Money minOrderValue, LocalDate expiryDate, int remainingUses, Money amount) {
    super(code, minOrderValue, expiryDate, remainingUses);
    this.amount = Guard.positive(amount, "Số tiền giảm");
  }

  /**
   * Trả số tiền giảm cố định; lớp cha tiếp tục giới hạn theo tiền hàng.
   */
  @Override
  protected Money computeDiscount(Money subtotal) {
    return amount;
  }

  /**
   * Trả số tiền giảm cố định.
   */
  public Money getAmount() {
    return amount;
  }

  /**
   * Tạo mô tả số tiền giảm cố định.
   */
  @Override
  public String getDescription() {
    return "Giảm " + amount;
  }
}

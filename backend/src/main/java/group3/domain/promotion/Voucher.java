package group3.domain.promotion;

import group3.domain.common.BaseEntity;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Lớp trừu tượng kiểm tra điều kiện dùng mã giảm giá và quản lý lượt sử dụng. Lớp con định nghĩa công thức
 * giảm; mức giảm không vượt tiền hàng.
 */
public abstract class Voucher extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Mã voucher đã chuẩn hóa.
  private final String code;
  // Tiền hàng tối thiểu để dùng voucher.
  private final Money minOrderValue;
  // Ngày cuối cùng voucher còn hiệu lực.
  private LocalDate expiryDate;
  // Số lượt voucher còn có thể sử dụng.
  private int remainingUses;
  // Quản lý có thể tạm ngừng voucher mà không xóa khỏi lịch sử đơn hàng.
  private boolean active = true;

  /**
   * Chuẩn hóa mã viết hoa, kiểm tra giá trị tối thiểu, hạn dùng và lượt sử dụng không âm.
   */
  protected Voucher(String code, Money minOrderValue, LocalDate expiryDate, int remainingUses) {
    super();
    this.code = Guard.notBlank(code, "Mã voucher").toUpperCase(Locale.ROOT);
    this.minOrderValue = Guard.notNull(minOrderValue, "Giá trị đơn tối thiểu");
    this.expiryDate = Guard.notNull(expiryDate, "Ngày hết hạn");
    this.remainingUses = Guard.notNegative(remainingUses, "Số lượt sử dụng");
  }

  /**
   * Để lớp con tính mức giảm theo loại voucher, trước khi lớp cha giới hạn theo tiền hàng.
   */
  protected abstract Money computeDiscount(Money subtotal);

  /**
   * Để lớp con mô tả mức ưu đãi.
   */
  public abstract String getDescription();

  /**
   * Kiểm tra hạn dùng, lượt còn lại và giá trị đơn tối thiểu; mức giảm cuối cùng không vượt tiền hàng.
   */
  public Money calculateDiscount(Money subtotal, LocalDate today) {
    if (!active) {
      throw new BusinessRuleException("VOUCHER_INACTIVE");
    }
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

  /**
   * Trừ một lượt sau khi đã kiểm tra điều kiện và giữ hàng cho đơn.
   */
  public void use() {
    if (remainingUses <= 0) throw new BusinessRuleException("VOUCHER_EXHAUSTED");
    remainingUses--;
  }

  /**
   * Hoàn lại một lượt khi quy trình đơn hàng giải phóng ưu đãi đã giữ.
   */
  public void giveBack() {
    remainingUses++;
  }

  /**
   * Đổi ngày hết hạn; không nhận ngày trước hôm nay để tránh tạo voucher đã hết hạn.
   */
  public void reschedule(LocalDate newExpiryDate, LocalDate today) {
    Guard.notNull(newExpiryDate, "Ngày hết hạn");
    if (newExpiryDate.isBefore(Guard.notNull(today, "Ngày hiện tại")))
      throw new ValidationException("INVALID_EXPIRY_DATE");
    expiryDate = newExpiryDate;
  }

  /**
   * Đặt lại số lượt còn dùng được, không nhận số âm.
   */
  public void changeRemainingUses(int uses) {
    remainingUses = Guard.notNegative(uses, "Số lượt sử dụng");
  }

  /**
   * Tạm ngừng voucher; các đơn đã đặt vẫn giữ mức giảm đã chốt.
   */
  public void deactivate() {
    active = false;
  }

  /**
   * Cho phép voucher được áp dụng lại.
   */
  public void activate() {
    active = true;
  }

  /**
   * Kiểm tra voucher đang được phép áp dụng.
   */
  public boolean isActive() {
    return active;
  }

  /**
   * Trả mã voucher.
   */
  public String getCode() {
    return code;
  }

  /**
   * Trả giá trị đơn tối thiểu.
   */
  public Money getMinOrderValue() {
    return minOrderValue;
  }

  /**
   * Trả ngày hết hạn.
   */
  public LocalDate getExpiryDate() {
    return expiryDate;
  }

  /**
   * Trả số lượt sử dụng còn lại.
   */
  public int getRemainingUses() {
    return remainingUses;
  }

  /**
   * Trả chuỗi mô tả đối tượng để hiển thị.
   */
  @Override
  public String toString() {
    return code + ": " + getDescription();
  }
}

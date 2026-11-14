package group3.presentation.contract.promotion;

import group3.domain.promotion.FixedVoucher;
import group3.domain.promotion.PercentVoucher;
import group3.domain.promotion.Voucher;
import group3.presentation.contract.common.MoneyResponse;
import java.time.LocalDate;

/**
 * Dữ liệu voucher cho màn hình quản trị; các trường amount, percent, max_discount chỉ có giá trị theo loại.
 *
 * @param voucherId ID voucher.
 * @param code Mã voucher.
 * @param type Loại voucher: FIXED hoặc PERCENT.
 * @param description Mô tả mức giảm.
 * @param minOrderValue Tiền hàng tối thiểu.
 * @param expiryDate Ngày hết hạn theo UTC.
 * @param remainingUses Số lượt còn lại.
 * @param active Voucher đang được áp dụng hay không.
 * @param amount Số tiền giảm của voucher FIXED, null với loại khác.
 * @param percent Tỷ lệ giảm của voucher PERCENT, null với loại khác.
 * @param maxDiscount Mức giảm tối đa của voucher PERCENT, null với loại khác.
 */
public record VoucherResponse(
    String voucherId,
    String code,
    String type,
    String description,
    MoneyResponse minOrderValue,
    LocalDate expiryDate,
    int remainingUses,
    boolean active,
    MoneyResponse amount,
    Integer percent,
    MoneyResponse maxDiscount) {
  /**
   * Ánh xạ voucher theo loại cụ thể.
   */
  public static VoucherResponse of(Voucher v) {
    FixedVoucher fixed = v instanceof FixedVoucher f ? f : null;
    PercentVoucher percent = v instanceof PercentVoucher p ? p : null;
    return new VoucherResponse(
        v.getId(),
        v.getCode(),
        fixed != null ? "FIXED" : "PERCENT",
        v.getDescription(),
        MoneyResponse.of(v.getMinOrderValue()),
        v.getExpiryDate(),
        v.getRemainingUses(),
        v.isActive(),
        fixed == null ? null : MoneyResponse.of(fixed.getAmount()),
        percent == null ? null : percent.getPercent(),
        percent == null ? null : MoneyResponse.of(percent.getMaxDiscount()));
  }
}

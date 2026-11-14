package group3.presentation.contract.promotion;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Dữ liệu JSON tạo voucher. Loại FIXED cần amount; loại PERCENT cần percent và max_discount.
 *
 * @param code Mã voucher.
 * @param type FIXED hoặc PERCENT.
 * @param minOrderValue Tiền hàng tối thiểu VND.
 * @param expiryDate Ngày hết hạn theo UTC.
 * @param remainingUses Số lượt sử dụng.
 * @param amount Số tiền giảm cho loại FIXED.
 * @param percent Tỷ lệ giảm 1–100 cho loại PERCENT.
 * @param maxDiscount Mức giảm tối đa cho loại PERCENT.
 */
public record CreateVoucherRequest(
    String code,
    String type,
    BigDecimal minOrderValue,
    LocalDate expiryDate,
    int remainingUses,
    BigDecimal amount,
    Integer percent,
    BigDecimal maxDiscount) {}

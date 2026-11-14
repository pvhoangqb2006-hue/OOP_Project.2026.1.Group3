package group3.presentation.contract.promotion;

import java.time.LocalDate;

/**
 * Dữ liệu JSON cập nhật voucher; trường bỏ trống được giữ nguyên.
 *
 * @param expiryDate Ngày hết hạn mới.
 * @param remainingUses Số lượt còn lại mới.
 * @param active Bật hoặc tạm ngừng voucher.
 */
public record UpdateVoucherRequest(LocalDate expiryDate, Integer remainingUses, Boolean active) {}

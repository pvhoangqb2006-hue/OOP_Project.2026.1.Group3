package group3.presentation.http.promotion;

import group3.application.promotion.VoucherService;
import group3.domain.promotion.Voucher;
import group3.presentation.contract.common.PageResponse;
import group3.presentation.contract.promotion.CreateVoucherRequest;
import group3.presentation.contract.promotion.UpdateVoucherRequest;
import group3.presentation.contract.promotion.VoucherResponse;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.math.BigDecimal;
import java.util.Locale;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API quản lý voucher: nhân viên xem danh sách; quản lý tạo voucher cố định/phần trăm, đổi hạn dùng, số
 * lượt và bật/tắt.
 */
@RestController
@RequestMapping("/api/v1/admin/vouchers")
public final class VoucherAdminController {
  // Dịch vụ quản lý voucher.
  private final VoucherService vouchers;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public VoucherAdminController(VoucherService vouchers) {
    this.vouchers = vouchers;
  }

  /**
   * Trả toàn bộ voucher.
   */
  @GetMapping
  public PageResponse<VoucherResponse> list() {
    return new PageResponse<>(
        vouchers.viewVouchers().stream().map(VoucherResponse::of).toList(), null);
  }

  /**
   * Tạo voucher theo loại FIXED hoặc PERCENT và trả HTTP 201.
   */
  @PostMapping
  public ResponseEntity<VoucherResponse> create(@RequestBody CreateVoucherRequest input) {
    String type = Guard.notBlank(input.type(), "Loại voucher").toUpperCase(Locale.ROOT);
    Voucher voucher =
        switch (type) {
          case "FIXED" ->
              vouchers.createFixedVoucher(
                  input.code(),
                  money(input.minOrderValue()),
                  input.expiryDate(),
                  input.remainingUses(),
                  money(input.amount()));
          case "PERCENT" ->
              vouchers.createPercentVoucher(
                  input.code(),
                  money(input.minOrderValue()),
                  input.expiryDate(),
                  input.remainingUses(),
                  Guard.notNull(input.percent(), "Phần trăm"),
                  money(input.maxDiscount()));
          default -> throw new ValidationException("INVALID_VOUCHER_TYPE");
        };
    return ResponseEntity.status(201).body(VoucherResponse.of(voucher));
  }

  /**
   * Đổi hạn dùng, số lượt hoặc trạng thái áp dụng của voucher.
   */
  @PatchMapping("/{id}")
  public VoucherResponse update(@PathVariable String id, @RequestBody UpdateVoucherRequest input) {
    return VoucherResponse.of(
        vouchers.updateVoucher(id, input.expiryDate(), input.remainingUses(), input.active()));
  }

  /**
   * Chuyển số tiền VND bắt buộc sang Money.
   */
  private static Money money(BigDecimal amount) {
    return new Money(Guard.notNull(amount, "Số tiền"), "VND");
  }
}

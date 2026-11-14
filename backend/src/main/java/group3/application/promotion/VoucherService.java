package group3.application.promotion;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.promotion.FixedVoucher;
import group3.domain.promotion.PercentVoucher;
import group3.domain.promotion.Voucher;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Dịch vụ quản lý voucher: nhân viên xem danh sách, quản lý tạo voucher giảm cố định/phần trăm, đổi hạn dùng,
 * số lượt và bật/tắt voucher. Voucher không bị xóa để giữ lịch sử của các đơn đã dùng.
 */
public final class VoucherService {
  // Repository lưu mã giảm giá.
  private final Repository<Voucher> vouchers;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;
  // Nguồn thời gian để kiểm tra ngày hết hạn theo UTC.
  private final Clock clock;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public VoucherService(
      Repository<Voucher> vouchers, UnitOfWork tx, AccessPolicy access, Clock clock) {
    this.vouchers = vouchers;
    this.tx = tx;
    this.access = access;
    this.clock = clock;
  }

  /**
   * Cho nhân viên xem toàn bộ voucher theo thứ tự mã.
   */
  public List<Voucher> viewVouchers() {
    return tx.read(
        () -> {
          access.staff();
          return vouchers.findAll().stream().sorted(Comparator.comparing(Voucher::getCode)).toList();
        });
  }

  /**
   * Cho quản lý tạo voucher giảm một số tiền cố định với mã chưa tồn tại.
   */
  public Voucher createFixedVoucher(
      String code, Money minOrderValue, LocalDate expiryDate, int remainingUses, Money amount) {
    return tx.write(
        () -> {
          access.manager();
          checkNew(code, expiryDate);
          Voucher voucher =
              new FixedVoucher(code, minOrderValue, expiryDate, remainingUses, amount);
          vouchers.insert(voucher);
          return voucher;
        });
  }

  /**
   * Cho quản lý tạo voucher giảm theo phần trăm có mức giảm tối đa.
   */
  public Voucher createPercentVoucher(
      String code,
      Money minOrderValue,
      LocalDate expiryDate,
      int remainingUses,
      int percent,
      Money maxDiscount) {
    return tx.write(
        () -> {
          access.manager();
          checkNew(code, expiryDate);
          Voucher voucher =
              new PercentVoucher(
                  code, minOrderValue, expiryDate, remainingUses, percent, maxDiscount);
          vouchers.insert(voucher);
          return voucher;
        });
  }

  /**
   * Cho quản lý đổi hạn dùng, số lượt hoặc trạng thái áp dụng; trường null được giữ nguyên.
   */
  public Voucher updateVoucher(
      String id, LocalDate expiryDate, Integer remainingUses, Boolean active) {
    return tx.write(
        () -> {
          access.manager();
          Voucher voucher = vouchers.getById(id);
          if (expiryDate != null) voucher.reschedule(expiryDate, LocalDate.now(clock));
          if (remainingUses != null) voucher.changeRemainingUses(remainingUses);
          if (active != null) {
            if (active) voucher.activate();
            else voucher.deactivate();
          }
          vouchers.save(voucher);
          return voucher;
        });
  }

  /**
   * Kiểm tra mã chưa trùng (không phân biệt hoa/thường) và ngày hết hạn không ở quá khứ.
   */
  private void checkNew(String code, LocalDate expiryDate) {
    String normalized = Guard.notBlank(code, "Mã voucher").toUpperCase(Locale.ROOT);
    if (!normalized.matches("[A-Z0-9_-]{3,32}")) throw new ValidationException("INVALID_VOUCHER_CODE");
    if (Guard.notNull(expiryDate, "Ngày hết hạn").isBefore(LocalDate.now(clock)))
      throw new ValidationException("INVALID_EXPIRY_DATE");
    if (vouchers.findAll().stream().anyMatch(v -> v.getCode().equals(normalized)))
      throw new ConflictException("VOUCHER_EXISTS");
  }
}

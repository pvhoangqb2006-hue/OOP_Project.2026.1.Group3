package group3.application.promotion;

import group3.support.fixture.BackendFixture;
import group3.domain.order.PaymentMethod;
import group3.domain.promotion.PercentVoucher;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Quản lý tạo, sửa, tạm ngừng voucher; nhân viên chỉ được xem. */
class VoucherManagementTests {
  private static final LocalDate TODAY = LocalDate.parse("2026-10-21");

  @Test
  void managerCreatesVouchersWithUniqueCodesAndValidDates() {
    var f = new BackendFixture();
    f.identity.set(f.staff);
    assertThrows(
        AccessDeniedException.class,
        () -> f.voucherService.createFixedVoucher("SALE10K", Money.ZERO, TODAY, 5, Money.of(10000)));
    f.identity.set(f.manager);
    var fixed =
        f.voucherService.createFixedVoucher("sale10k", Money.of(50000), TODAY, 5, Money.of(10000));
    assertEquals("SALE10K", fixed.getCode());
    var percent =
        f.voucherService.createPercentVoucher(
            "PCT20", Money.ZERO, TODAY.plusDays(30), 2, 20, Money.of(30000));
    assertInstanceOf(PercentVoucher.class, percent);
    assertThrows(
        ConflictException.class,
        () -> f.voucherService.createFixedVoucher("SALE10k", Money.ZERO, TODAY, 1, Money.of(1000)));
    assertThrows(
        ValidationException.class,
        () -> f.voucherService.createFixedVoucher("OLD", Money.ZERO, TODAY.minusDays(1), 1, Money.of(1000)));
    assertThrows(
        ValidationException.class,
        () -> f.voucherService.createFixedVoucher("x y", Money.ZERO, TODAY, 1, Money.of(1000)));
    f.identity.set(f.staff);
    assertEquals(
        java.util.List.of("PCT20", "SALE10K"),
        f.voucherService.viewVouchers().stream().map(v -> v.getCode()).toList());
  }

  @Test
  void inactiveVoucherIsRejectedAtCheckoutUntilReactivated() {
    var f = new BackendFixture();
    f.identity.set(f.manager);
    var voucher =
        f.voucherService.createFixedVoucher("STOP", Money.ZERO, TODAY, 3, Money.of(10000));
    f.voucherService.updateVoucher(voucher.getId(), null, null, false);
    f.identity.set(f.customer);
    f.cart(1);
    assertThrows(
        BusinessRuleException.class,
        () -> f.place(f.orders, PaymentMethod.COD, UUID.randomUUID().toString(), "STOP"));
    f.identity.set(f.manager);
    var updated = f.voucherService.updateVoucher(voucher.getId(), TODAY.plusDays(7), 1, true);
    assertTrue(updated.isActive());
    assertEquals(TODAY.plusDays(7), updated.getExpiryDate());
    assertThrows(
        ValidationException.class,
        () -> f.voucherService.updateVoucher(voucher.getId(), TODAY.minusDays(2), null, null));
    assertThrows(
        ValidationException.class, () -> f.voucherService.updateVoucher(voucher.getId(), null, -1, null));
    f.identity.set(f.customer);
    var order = f.place(f.orders, PaymentMethod.COD, UUID.randomUUID().toString(), "stop");
    assertEquals(Money.of(10000), order.getDiscount());
    f.identity.set(f.manager);
    assertEquals(0, f.voucherService.viewVouchers().getFirst().getRemainingUses());
  }
}

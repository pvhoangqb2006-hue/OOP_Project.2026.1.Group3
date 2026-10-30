package group3.application.inventory;

import group3.support.fixture.BackendFixture;
import group3.domain.approval.RequestStatus;
import group3.domain.order.PaymentMethod;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng InventoryApproval; mỗi test có bộ dữ liệu độc lập. */
class InventoryApprovalTests {
  @Test
  void approvedRestockAndAbsoluteAdjustmentChangeInventoryOnlyAfterApproval() {
    var f = new BackendFixture();
    f.identity.set(f.staff);
    var restock = f.inventory.requestProducts(f.product, f.sku, 5, "Supplier");
    assertEquals(10, f.stock());
    f.identity.set(f.manager);
    f.approvals.approve(restock.getId());
    assertEquals(15, f.stock());
    var adjust = f.inventory.updateStock(f.product, f.sku, 4);
    f.approvals.approve(adjust.getId());
    assertEquals(4, f.stock());
    assertThrows(ValidationException.class, () -> f.currentProduct().getVariants().getFirst().checkCanSell(0));
    assertThrows(ValidationException.class, () -> f.inventory.requestProducts(f.product, f.sku, 0, "Supplier"));
  }

  @Test
  void staleStockApprovalCannotOverwriteACompletedSale() {
    var f = new BackendFixture();
    f.identity.set(f.manager);
    var change = f.inventory.updateStock(f.product, f.sku, 10);
    f.identity.set(f.customer);
    f.cart(2);
    f.place(PaymentMethod.COD);
    f.identity.set(f.manager);
    assertThrows(ConflictException.class, () -> f.approvals.approve(change.getId()));
    assertEquals(8, f.stock());
    assertEquals(
        RequestStatus.PENDING, f.tx.read(() -> f.changes.getById(change.getId()).getStatus()));
  }
}

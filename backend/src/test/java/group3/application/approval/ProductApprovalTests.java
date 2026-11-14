package group3.application.approval;

import group3.support.fixture.BackendFixture;
import group3.domain.catalog.ProductStatus;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.money.Money;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Nhân viên đề xuất; quản lý duyệt/từ chối; danh mục công khai phản ánh quyết định. */
class ProductApprovalTests {
  @Test
  void productUpdateCannotBeApprovedIntoADeletedCategory() {
    var f = new BackendFixture();
    f.identity.set(f.manager);
    var category = f.management.addCategory("Alternate");
    var update = f.management.updateProduct(f.product, "Updated", "", "Brand", category.getId());
    f.management.deleteCategory(category.getId());
    var error = assertThrows(ConflictException.class, () -> f.approvals.approve(update.getId()));
    assertEquals("CATEGORY_CHANGED", error.getMessage());
    assertEquals(f.category, f.currentProduct().getCategory().getId());
    assertTrue(f.approvals.pending().stream().anyMatch(request -> request.getId().equals(update.getId())));
  }

  @Test
  void newProductIsHiddenUntilManagerApprovesThenCanBeUpdatedAndRemoved() {
    var f = new BackendFixture();
    f.identity.set(f.staff);
    var add = f.management.addProduct("New", "Description", "Brand", f.category, Money.of(200000),
        List.of("M", "L"), List.of("Black", "White"), 2);
    String id = add.getProduct().getId();
    assertEquals(4, add.getProduct().getVariants().size());
    assertThrows(NotFoundException.class, () -> f.catalog.viewProductDetails(id));
    assertThrows(AccessDeniedException.class, () -> f.approvals.approve(add.getId()));
    f.identity.set(f.manager);
    f.approvals.approve(add.getId());
    assertEquals(ProductStatus.ACTIVE, f.catalog.viewProductDetails(id).getStatus());
    var update = f.management.updateProduct(id, "Updated", "New description", "Brand", f.category);
    f.approvals.approve(update.getId());
    assertEquals("Updated", f.catalog.viewProductDetails(id).getName());
    var remove = f.management.removeProduct(id);
    f.approvals.approve(remove.getId());
    assertThrows(NotFoundException.class, () -> f.catalog.viewProductDetails(id));
  }

  @Test
  void rejectedAdditionIsMarkedAndStalePriceRequestCannotOverwriteNewPrice() {
    var f = new BackendFixture();
    f.identity.set(f.manager);
    var add = f.management.addProduct("Rejected", "", "Brand", f.category, Money.of(200000),
        List.of("M"), List.of("Black"), 1);
    f.approvals.reject(add.getId(), "Not accepted");
    assertEquals(ProductStatus.REJECTED, f.tx.read(() -> f.products.getById(add.getProduct().getId()).getStatus()));
    var first = f.management.managePrice(f.product, Money.of(110000));
    var stale = f.management.managePrice(f.product, Money.of(120000));
    f.approvals.approve(first.getId());
    assertThrows(ConflictException.class, () -> f.approvals.approve(stale.getId()));
    assertEquals(Money.of(110000), f.currentProduct().getPrice());
  }
}

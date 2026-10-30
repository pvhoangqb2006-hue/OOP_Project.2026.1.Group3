package group3.application.catalog;

import group3.support.fixture.BackendFixture;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Nhân viên thêm, đổi tên và xóa danh mục chưa dùng. */
class CategoryTests {
  @Test
  void categoryLifecycleAndUniqueness() {
    var f = new BackendFixture();
    f.identity.set(f.staff);
    var category = f.management.addCategory("Accessories");
    assertThrows(ConflictException.class, () -> f.management.addCategory(" accessories "));
    f.management.renameCategory(category.getId(), "Shoes");
    assertTrue(f.catalog.getCategories().stream().anyMatch(c -> c.getName().equals("Shoes")));
    f.management.deleteCategory(category.getId());
    assertEquals(1, f.catalog.getCategories().size());
    assertThrows(BusinessRuleException.class, () -> f.management.deleteCategory(f.category));
  }
}

package group3.application.catalog;

import group3.support.fixture.BackendFixture;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** URL ảnh được kiểm tra và ảnh đầu tiên là ảnh chính. */
class ProductImageTests {
  @Test
  void addInspectAndRemoveImages() {
    var f = new BackendFixture();
    f.identity.set(f.staff);
    assertThrows(ValidationException.class, () -> f.management.addProductImage(f.product, "file:///photo"));
    f.management.addProductImage(f.product, "https://example.test/one.jpg");
    f.management.addProductImage(f.product, "https://example.test/two.jpg");
    assertThrows(BusinessRuleException.class, () -> f.management.addProductImage(f.product, "https://example.test/one.jpg"));
    assertEquals("https://example.test/one.jpg", f.currentProduct().getMainImage());
    f.management.removeProductImage(f.product, "https://example.test/one.jpg");
    assertEquals("https://example.test/two.jpg", f.catalog.inspectProductImages(f.product).getFirst());
  }
}

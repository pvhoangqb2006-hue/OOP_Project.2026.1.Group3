package group3.application.catalog;

import group3.support.fixture.BackendFixture;
import group3.domain.catalog.ProductFilter;
import group3.domain.catalog.ProductSort;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Tra cứu, lọc, sắp xếp và phân trang danh mục công khai. */
class CatalogTests {
  @Test
  void publicCatalogSearchFilterAndSortWorkWithoutLogin() {
    var f = new BackendFixture();
    f.addProduct("Áo trắng", "Brand B");
    f.identity.remove();
    assertEquals("Áo trắng", f.catalog.searchProducts("ao trang").getFirst().getName());
    var filter = new ProductFilter().brand("brand a").size("m").color("black")
        .priceBetween(Money.of(90000), Money.of(110000));
    assertEquals(List.of(f.product), f.catalog.filterProducts(filter).stream().map(p -> p.getId()).toList());
    assertEquals(2, f.catalog.sortProducts(f.catalog.browseProducts(), ProductSort.NAME).size());
    assertThrows(AccessDeniedException.class, () -> f.catalog.browseAllProducts());
  }

  @Test
  void paginationDoesNotRepeatAndRejectsChangedFiltersOrCatalog() {
    var f = new BackendFixture();
    f.addProduct("Other", "Other");
    var first = f.catalog.page(null, 1, null);
    assertNotNull(first.nextCursor());
    var second = f.catalog.page(first.nextCursor(), 1, null);
    assertNotEquals(first.items().getFirst().getId(), second.items().getFirst().getId());
    assertNull(second.nextCursor());
    assertThrows(ConflictException.class, () -> f.catalog.page(first.nextCursor(), 2, null));
    f.addProduct("Third", "Other");
    assertThrows(ConflictException.class, () -> f.catalog.page(first.nextCursor(), 1, null));
    assertThrows(ValidationException.class, () -> f.catalog.page("%%%", 1, null));
    assertThrows(ValidationException.class, () -> f.catalog.page(null, 0, null));
  }
}

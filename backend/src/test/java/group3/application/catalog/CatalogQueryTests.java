package group3.application.catalog;

import group3.support.fixture.BackendFixture;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductSort;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Tìm kiếm, lọc và sắp xếp kết hợp với phân trang của API catalog. */
class CatalogQueryTests {
  @Test
  void keywordFiltersAndSortWorkTogetherAcrossPages() {
    var f = new BackendFixture();
    f.addProduct("Áo sơ mi trắng", "Brand B");
    f.addProduct("Áo thun trắng", "Brand B");
    f.addProduct("Quần tây", "Brand B");
    f.identity.remove();
    var query =
        new CatalogQuery("ao", null, "brand b", null, null, "m", "white", ProductSort.NAME);
    var first = f.catalog.page(query, null, 1);
    assertEquals("Áo sơ mi trắng", first.items().getFirst().getName());
    assertNotNull(first.nextCursor());
    var second = f.catalog.page(query, first.nextCursor(), 1);
    assertEquals("Áo thun trắng", second.items().getFirst().getName());
    assertNull(second.nextCursor());
    var other = new CatalogQuery("ao", null, null, null, null, null, null, ProductSort.NAME);
    assertThrows(ConflictException.class, () -> f.catalog.page(other, first.nextCursor(), 1));
  }

  @Test
  void priceRangeCategoryAndInvalidInputs() {
    var f = new BackendFixture();
    f.addProduct("Second", "Brand B");
    f.identity.remove();
    var byCategory = f.catalog.page(CatalogQuery.byCategory(f.category), null, 10);
    assertEquals(2, byCategory.items().size());
    assertTrue(f.catalog.page(CatalogQuery.byCategory("missing"), null, 10).items().isEmpty());
    var cheap =
        new CatalogQuery(null, null, null, Money.of(1), Money.of(50000), null, null, null);
    assertTrue(f.catalog.page(cheap, null, 10).items().isEmpty());
    var exact =
        new CatalogQuery(
            null, null, null, Money.of(100000), Money.of(100000), null, null, ProductSort.PRICE_ASC);
    assertEquals(2, f.catalog.page(exact, null, 10).items().size());
    assertThrows(
        ValidationException.class,
        () -> new CatalogQuery(null, null, null, Money.of(2), Money.of(1), null, null, null));
    assertThrows(ValidationException.class, () -> f.catalog.page(CatalogQuery.all(), "bm90LWEtY3Vyc29y", 51));
    String forged =
        java.util.Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                (f.tx.read(f.tx::catalogRevision) + "|" + CatalogQuery.all().fingerprint(1) + "|-4")
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    assertThrows(ValidationException.class, () -> f.catalog.page(CatalogQuery.all(), forged, 1));
    List<Product> all = f.catalog.page(CatalogQuery.all(), null, 50).items();
    assertEquals(all.stream().map(Product::getId).sorted().toList(), all.stream().map(Product::getId).toList());
  }
}

package group3.application.catalog;

import static org.junit.jupiter.api.Assertions.*;

import group3.application.catalog.CatalogDirectory.Branch;
import group3.application.port.persistence.CatalogMetadata.Classification;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.Product.ImportedVariant;
import group3.domain.catalog.ProductSort;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import group3.support.fixture.BackendFixture;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CatalogGroupingTests {
  private final BackendFixture fixture = new BackendFixture();
  private final Map<String, Classification> rows = new HashMap<>();
  private final CatalogService catalog = new CatalogService(fixture.products, fixture.categories,
      fixture.orderRows, fixture.tx, fixture.access, ids -> rows);
  private final Branch branch = new Branch("Ladieswear", null, null, null, null);

  CatalogGroupingTests() {
    fixture.tx.run(() -> {
      var category = new Category("hm-type-49", "Top");
      fixture.categories.insert(category);
      // Deliberately insert a cheaper, higher ID before the default representative.
      add(category, "0108775044", "0108775", "Black", 100000);
      add(category, "0108775015", "0108775", "White", 300000);
      add(category, "0108775051", "0108775", "Blue", 250000);
      add(category, "0110065001", "0110065", "White", 200000);
    });
  }

  private void add(Category category, String id, String code, String color, long price) {
    rows.put(id, new Classification(code, "Ladieswear", "Ladieswear", "Garment Upper body", "Solid"));
    fixture.products.insert(Product.importActive(id, "Strap top", "", "H&M", category,
        Money.of(price), List.of(new ImportedVariant(id + "-M", "M", color, 5)), List.of()));
  }

  @Test
  void groupsAfterFilteringButBeforeSortingAndPagination() {
    var selection = catalog.directory().select(branch);
    var first = catalog.page(CatalogQuery.all(), null, 1, selection);
    assertEquals(2, first.total());
    assertEquals("0108775015", first.items().getFirst().getId());
    assertNotNull(first.nextCursor());
    var last = catalog.page(CatalogQuery.all(), first.nextCursor(), 1, selection);
    assertEquals("0110065001", last.items().getFirst().getId());
    assertNull(last.nextCursor());

    var cheapFirst = new CatalogQuery(null, null, null, null, null, null, null, ProductSort.PRICE_ASC);
    assertEquals(List.of("0110065001", "0108775015"), catalog.page(cheapFirst, null, 12, selection)
        .items().stream().map(Product::getId).toList());
    var black = new CatalogQuery(null, null, null, null, null, "M", "Black", null);
    var filtered = catalog.page(black, null, 12, selection);
    assertEquals(1, filtered.total());
    assertEquals("0108775044", filtered.items().getFirst().getId());
    assertEquals("0108775051", catalog.viewProductDetails("0108775051").getId());
  }

  @Test
  void changingOnlyTheDatabaseProductCodeExpiresTheOldCursor() {
    var first = catalog.page(CatalogQuery.all(), null, 1, catalog.directory().select(branch));
    rows.put("0108775044", new Classification("0123456", "Ladieswear", "Ladieswear",
        "Garment Upper body", "Solid"));
    var updated = catalog.directory().select(branch);
    assertEquals(3, catalog.page(CatalogQuery.all(), null, 12, updated).total());
    assertThrows(ConflictException.class,
        () -> catalog.page(CatalogQuery.all(), first.nextCursor(), 1, updated));
  }
}

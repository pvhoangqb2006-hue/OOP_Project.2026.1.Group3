package group3.frontend.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.domain.catalog.CatalogTaxonomyRegistry;
import group3.frontend.domain.catalog.SaleDepartment;
import group3.frontend.domain.catalog.StoreDepartment;
import group3.frontend.domain.catalog.TaxonomyModels.EditorialCampaign;
import group3.frontend.domain.catalog.TaxonomyModels.MenuColumn;
import group3.frontend.domain.catalog.TaxonomyModels.MenuEntry;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogTaxonomyTest {
  @Test
  void registersAllHmKaggleDepartmentsAndResolvesCategoriesPolymorphically() {
    CatalogTaxonomyRegistry registry = new CatalogTaxonomyRegistry();
    List<StoreDepartment> all = registry.departments();

    assertEquals(6, all.size());
    assertEquals(
        List.of("Ladies", "Men", "Divided", "Kids & Baby", "Sport", "Sale"),
        all.stream().map(StoreDepartment::displayName).toList());
    assertEquals(5, registry.nonSaleDepartments().size());

    List<Category> liveCategories = List.of(
        new Category("cat-shirts", "Demo shirts"),
        new Category("cat-dresses", "Ladieswear Dresses"));

    StoreDepartment ladies = registry.findByCode("LADIES").orElseThrow();
    List<MenuColumn> ladiesColumns = ladies.buildMegaMenu(liveCategories);
    assertFalse(ladiesColumns.isEmpty());

    MenuEntry dressesEntry = ladiesColumns.getFirst().entries().stream()
        .filter(e -> e.label().equals("Dresses"))
        .findFirst()
        .orElseThrow();
    assertEquals("cat-dresses", dressesEntry.filter().categoryId());

    MenuEntry shirtsEntry = ladiesColumns.getFirst().entries().stream()
        .filter(e -> e.label().equals("Blouses & Shirts"))
        .findFirst()
        .orElseThrow();
    assertEquals("cat-shirts", shirtsEntry.filter().categoryId());

    // Unmatched entries gracefully fall back to keyword search query.
    MenuEntry trousersEntry = ladiesColumns.getFirst().entries().stream()
        .filter(e -> e.label().equals("Trousers & Jeans"))
        .findFirst()
        .orElseThrow();
    assertEquals("Trousers", trousersEntry.filter().query());

    assertEquals(
        "LADIES",
        registry.resolveDepartmentForCategory(new Category("cat-dresses", "Ladieswear Dresses"))
            .orElseThrow()
            .code());
  }

  @Test
  void saleDepartmentContainsZeroNumericDiscountsOrPriceNumbers() {
    CatalogTaxonomyRegistry registry = new CatalogTaxonomyRegistry();
    StoreDepartment sale = registry.findByCode("SALE").orElseThrow();
    assertTrue(sale instanceof SaleDepartment);
    assertTrue(sale.isSaleAccent());

    List<MenuColumn> columns = sale.buildMegaMenu(List.of(new Category("c1", "Shirts")));
    for (MenuColumn column : columns) {
      assertNoDigitsOrPercent(column.heading());
      for (MenuEntry entry : column.entries()) {
        assertNoDigitsOrPercent(entry.label());
        CatalogFilter filter = entry.filter();
        assertNotNull(filter);
        assertEquals(null, filter.minPrice());
        assertEquals(null, filter.maxPrice());
      }
    }

    EditorialCampaign campaign = sale.spotlightCampaign();
    assertNoDigitsOrPercent(campaign.eyebrow());
    assertNoDigitsOrPercent(campaign.title());
    assertNoDigitsOrPercent(campaign.subtitle());
    assertNoDigitsOrPercent(campaign.ctaLabel());
  }

  private static void assertNoDigitsOrPercent(String text) {
    assertNotNull(text);
    assertFalse(text.matches(".*\\d.*"), "Expected no digits in sale copy: " + text);
    assertFalse(text.contains("%"), "Expected no percent sign in sale copy: " + text);
  }
}

package group3.web.catalog;

import static org.junit.jupiter.api.Assertions.*;

import group3.presentation.contract.catalog.CategoryResponse;
import group3.web.catalog.taxonomy.CatalogTaxonomyRegistry;
import group3.web.catalog.taxonomy.SaleDepartment;
import group3.web.catalog.taxonomy.StoreDepartment;
import group3.web.catalog.taxonomy.TaxonomyModels.DepartmentMenuView;
import group3.web.catalog.taxonomy.TaxonomyModels.MenuColumn;
import group3.web.catalog.taxonomy.TaxonomyModels.MenuEntry;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogTaxonomyTest {
  @Test
  void providesAllSixKaggleDepartmentsAndRespectiveMenuLinks() {
    CatalogTaxonomyRegistry registry = new CatalogTaxonomyRegistry();
    List<StoreDepartment> departments = registry.departments();

    assertEquals(6, departments.size());
    assertEquals(
        List.of("LADIES", "MEN", "DIVIDED", "KIDS", "SPORT", "SALE"),
        departments.stream().map(StoreDepartment::code).toList());
    assertEquals(5, registry.nonSaleDepartments().size());

    List<CategoryResponse> liveCategories =
        List.of(
            new CategoryResponse("cat-dress", "Ladies Dresses"),
            new CategoryResponse("cat-hoodie", "Divided Hoodies"));

    List<DepartmentMenuView> views = registry.menuViews(liveCategories);
    assertEquals(6, views.size());

    DepartmentMenuView ladies = views.getFirst();
    assertEquals("Ladieswear", ladies.kaggleIndexGroup());
    assertFalse(ladies.columns().isEmpty());
    assertTrue(ladies.defaultHref().contains("dept=LADIES"));

    MenuEntry dressesEntry = ladies.columns().getFirst().entries().getFirst();
    assertEquals("Dresses", dressesEntry.label());
    assertTrue(dressesEntry.href().contains("category=cat-dress"));
    assertTrue(dressesEntry.href().contains("dept=LADIES"));

    assertEquals(
        "LADIES",
        registry.resolveDepartmentForCategory(new CategoryResponse("1", "Ladies Dresses"))
            .orElseThrow()
            .code());
    assertEquals(
        "SPORT",
        registry.resolveDepartmentForCategory(new CategoryResponse("2", "Sport Activewear"))
            .orElseThrow()
            .code());
  }

  @Test
  void saleDepartmentCopyAndLinksContainZeroDigitsOrPercentSigns() {
    SaleDepartment sale = new SaleDepartment();
    assertTrue(sale.isSaleAccent());
    assertHasNoDigitsOrPercent(sale.displayName());
    assertHasNoDigitsOrPercent(sale.kaggleIndexGroup());
    assertHasNoDigitsOrPercent(sale.tagline());

    DepartmentMenuView view =
        sale.toMenuView(List.of(new CategoryResponse("cat-tops", "Tops & Tees")));
    assertHasNoDigitsOrPercent(view.spotlight().eyebrow());
    assertHasNoDigitsOrPercent(view.spotlight().title());
    assertHasNoDigitsOrPercent(view.spotlight().subtitle());
    assertHasNoDigitsOrPercent(view.spotlight().ctaLabel());

    for (MenuColumn col : view.columns()) {
      assertHasNoDigitsOrPercent(col.heading());
      for (MenuEntry entry : col.entries()) {
        assertHasNoDigitsOrPercent(entry.label());
        assertNull(entry.filter().q() == null ? null : assertNoNumbersInFilter(entry.filter().q()));
      }
    }
  }

  private static String assertNoNumbersInFilter(String text) {
    assertHasNoDigitsOrPercent(text);
    return null;
  }

  private static void assertHasNoDigitsOrPercent(String value) {
    assertNotNull(value);
    assertFalse(value.chars().anyMatch(Character::isDigit), "Unexpected digit in Sale text: " + value);
    assertFalse(value.contains("%"), "Unexpected percent sign in Sale text: " + value);
  }
}

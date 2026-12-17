package group3.web.catalog.taxonomy;

import group3.presentation.contract.catalog.CategoryResponse;
import group3.web.catalog.taxonomy.TaxonomyModels.DepartmentMenuView;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public final class CatalogTaxonomyRegistry {
  private static final List<String> KAGGLE_COLOR_GROUPS =
      List.of(
          "Black",
          "White",
          "Off White",
          "Beige",
          "Grey",
          "Dark Grey",
          "Light Grey",
          "Dark Blue",
          "Blue",
          "Light Blue",
          "Red",
          "Dark Red",
          "Pink",
          "Light Pink",
          "Green",
          "Dark Green",
          "Khaki green",
          "Yellow",
          "Orange");

  private final List<StoreDepartment> departments;

  public CatalogTaxonomyRegistry() {
    this.departments =
        List.of(
            new LadiesDepartment(),
            new MenDepartment(),
            new DividedDepartment(),
            new KidsDepartment(),
            new SportDepartment(),
            new SaleDepartment());
  }

  public List<StoreDepartment> departments() {
    return departments;
  }

  public List<StoreDepartment> nonSaleDepartments() {
    return departments.stream().filter(dept -> !dept.isSaleAccent()).toList();
  }

  public List<String> kaggleColors() {
    return KAGGLE_COLOR_GROUPS;
  }

  public Optional<StoreDepartment> findByCode(String code) {
    if (code == null || code.isBlank()) {
      return Optional.empty();
    }
    return departments.stream()
        .filter(dept -> dept.code().equalsIgnoreCase(code.strip()))
        .findFirst();
  }

  public Optional<StoreDepartment> resolveDepartmentForCategory(CategoryResponse category) {
    if (category == null || category.name() == null || category.name().isBlank()) {
      return Optional.empty();
    }
    String lower = category.name().toLowerCase(Locale.ROOT);
    if (lower.contains("ladies") || lower.contains("women") || lower.contains("dress")
        || lower.contains("lingerie") || lower.contains("bra") || lower.contains("skirt")) {
      return findByCode("LADIES");
    }
    if (lower.contains("men") || lower.contains("polo")) {
      return findByCode("MEN");
    }
    if (lower.contains("divided") || lower.contains("street") || lower.contains("hoodie")) {
      return findByCode("DIVIDED");
    }
    if (lower.contains("kid") || lower.contains("baby") || lower.contains("child")) {
      return findByCode("KIDS");
    }
    if (lower.contains("sport") || lower.contains("active") || lower.contains("move")) {
      return findByCode("SPORT");
    }
    return Optional.empty();
  }

  public List<DepartmentMenuView> menuViews(List<CategoryResponse> liveCategories) {
    List<CategoryResponse> categories = liveCategories == null ? List.of() : liveCategories;
    return departments.stream().map(dept -> dept.toMenuView(categories)).toList();
  }
}

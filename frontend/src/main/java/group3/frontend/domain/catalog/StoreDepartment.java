package group3.frontend.domain.catalog;

import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.domain.catalog.TaxonomyModels.EditorialCampaign;
import group3.frontend.domain.catalog.TaxonomyModels.MenuColumn;
import group3.frontend.domain.catalog.TaxonomyModels.MenuEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public abstract class StoreDepartment {
  private final String code;
  private final String displayName;
  private final String kaggleIndexGroup;
  private final String tagline;
  private final boolean saleAccent;

  protected StoreDepartment(
      String code,
      String displayName,
      String kaggleIndexGroup,
      String tagline,
      boolean saleAccent) {
    this.code = Objects.requireNonNull(code, "code");
    this.displayName = Objects.requireNonNull(displayName, "displayName");
    this.kaggleIndexGroup = Objects.requireNonNull(kaggleIndexGroup, "kaggleIndexGroup");
    this.tagline = Objects.requireNonNull(tagline, "tagline");
    this.saleAccent = saleAccent;
  }

  public final String code() {
    return code;
  }

  public final String displayName() {
    return displayName;
  }

  public final String kaggleIndexGroup() {
    return kaggleIndexGroup;
  }

  public final String tagline() {
    return tagline;
  }

  public final boolean isSaleAccent() {
    return saleAccent;
  }

  public abstract List<MenuColumn> buildMegaMenu(List<Category> liveCategories);

  public abstract CatalogFilter defaultFilter(List<Category> liveCategories);

  public abstract EditorialCampaign spotlightCampaign();

  public abstract List<String> sizePresets();

  protected final MenuEntry categoryOrKeywordEntry(
      String label, String searchKeyword, String sortOverride, List<Category> liveCategories) {
    String matchedCategoryId = findMatchingCategoryId(label, searchKeyword, liveCategories);
    if (matchedCategoryId != null) {
      return new MenuEntry(
          label,
          new CatalogFilter("", matchedCategoryId, null, null, null, null, null, sortOverride));
    }
    return new MenuEntry(
        label,
        new CatalogFilter(searchKeyword, null, null, null, null, null, null, sortOverride));
  }

  protected final MenuEntry sortEntry(String label, String sortCode) {
    return new MenuEntry(
        label, new CatalogFilter("", null, null, null, null, null, null, sortCode));
  }

  protected final MenuColumn colorColumn(
      String heading, List<String> colors, String sortOverride) {
    List<MenuEntry> entries = new ArrayList<>();
    for (String color : colors) {
      entries.add(
          new MenuEntry(
              color, new CatalogFilter("", null, null, null, null, null, color, sortOverride)));
    }
    return new MenuColumn(heading, List.copyOf(entries));
  }

  protected final MenuColumn sizeColumn(
      String heading, List<String> sizes, String sortOverride) {
    List<MenuEntry> entries = new ArrayList<>();
    for (String size : sizes) {
      entries.add(
          new MenuEntry(
              size, new CatalogFilter("", null, null, null, null, size, null, sortOverride)));
    }
    return new MenuColumn(heading, List.copyOf(entries));
  }

  protected final MenuColumn liveCategoriesColumn(
      String heading, String sortOverride, List<Category> liveCategories, int limit) {
    List<MenuEntry> entries = new ArrayList<>();
    if (liveCategories != null) {
      int count = Math.min(limit, liveCategories.size());
      for (int i = 0; i < count; i++) {
        Category cat = liveCategories.get(i);
        entries.add(
            new MenuEntry(
                cat.name(),
                new CatalogFilter(
                    "", cat.categoryId(), null, null, null, null, null, sortOverride)));
      }
    }
    if (entries.isEmpty()) {
      entries.add(
          new MenuEntry(
              "All " + displayName,
              new CatalogFilter("", null, null, null, null, null, null, sortOverride)));
    }
    return new MenuColumn(heading, List.copyOf(entries));
  }

  private static String findMatchingCategoryId(
      String label, String keyword, List<Category> liveCategories) {
    if (liveCategories == null || liveCategories.isEmpty()) {
      return null;
    }
    String lowerLabel = label == null ? "" : label.toLowerCase(Locale.ROOT);
    String lowerKeyword = keyword == null ? "" : keyword.toLowerCase(Locale.ROOT);
    for (Category category : liveCategories) {
      if (category == null || category.name() == null || category.categoryId() == null) {
        continue;
      }
      String catName = category.name().toLowerCase(Locale.ROOT);
      if ((!lowerKeyword.isBlank()
              && (catName.contains(lowerKeyword) || lowerKeyword.contains(catName)))
          || (!lowerLabel.isBlank()
              && (catName.contains(lowerLabel) || lowerLabel.contains(catName)))) {
        return category.categoryId();
      }
    }
    return null;
  }
}

package group3.web.catalog.taxonomy;

import group3.presentation.contract.catalog.CategoryResponse;
import group3.web.catalog.taxonomy.TaxonomyModels.DepartmentMenuView;
import group3.web.catalog.taxonomy.TaxonomyModels.EditorialCampaign;
import group3.web.catalog.taxonomy.TaxonomyModels.FilterQuery;
import group3.web.catalog.taxonomy.TaxonomyModels.MenuColumn;
import group3.web.catalog.taxonomy.TaxonomyModels.MenuEntry;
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

  public abstract List<MenuColumn> buildMegaMenu(List<CategoryResponse> liveCategories);

  public abstract FilterQuery defaultFilter(List<CategoryResponse> liveCategories);

  public abstract EditorialCampaign spotlightCampaign(List<CategoryResponse> liveCategories);

  public abstract List<String> sizePresets();

  public final DepartmentMenuView toMenuView(List<CategoryResponse> liveCategories) {
    List<CategoryResponse> safeCategories = liveCategories == null ? List.of() : liveCategories;
    String defaultHref = defaultFilter(safeCategories).toShopHref(code);
    return new DepartmentMenuView(
        code,
        displayName,
        kaggleIndexGroup,
        tagline,
        saleAccent,
        defaultHref,
        List.copyOf(buildMegaMenu(safeCategories)),
        spotlightCampaign(safeCategories),
        List.copyOf(sizePresets()));
  }

  protected final MenuEntry filterEntry(String label, FilterQuery filter) {
    return new MenuEntry(label, filter, filter.toShopHref(code));
  }

  protected final MenuEntry categoryOrKeywordEntry(
      String label,
      String searchKeyword,
      String sortOverride,
      List<CategoryResponse> liveCategories) {
    String matchedCategoryId = findMatchingCategoryId(label, searchKeyword, liveCategories);
    FilterQuery filter =
        matchedCategoryId != null
            ? new FilterQuery("", matchedCategoryId, null, null, null, sortOverride)
            : new FilterQuery(searchKeyword, null, null, null, null, sortOverride);
    return filterEntry(label, filter);
  }

  protected final MenuEntry sortEntry(String label, String sortCode) {
    return filterEntry(label, new FilterQuery("", null, null, null, null, sortCode));
  }

  protected final MenuColumn colorColumn(
      String heading, List<String> colors, String sortOverride) {
    List<MenuEntry> entries = new ArrayList<>();
    for (String color : colors) {
      entries.add(filterEntry(color, new FilterQuery("", null, null, null, color, sortOverride)));
    }
    return new MenuColumn(heading, List.copyOf(entries));
  }

  protected final MenuColumn sizeColumn(
      String heading, List<String> sizes, String sortOverride) {
    List<MenuEntry> entries = new ArrayList<>();
    for (String size : sizes) {
      entries.add(filterEntry(size, new FilterQuery("", null, null, size, null, sortOverride)));
    }
    return new MenuColumn(heading, List.copyOf(entries));
  }

  protected final MenuColumn liveCategoriesColumn(
      String heading, String sortOverride, List<CategoryResponse> liveCategories, int limit) {
    List<MenuEntry> entries = new ArrayList<>();
    if (liveCategories != null) {
      int count = Math.min(limit, liveCategories.size());
      for (int i = 0; i < count; i++) {
        CategoryResponse cat = liveCategories.get(i);
        entries.add(
            filterEntry(
                cat.name(),
                new FilterQuery("", cat.categoryId(), null, null, null, sortOverride)));
      }
    }
    if (entries.isEmpty()) {
      entries.add(
          filterEntry(
              "All " + displayName, new FilterQuery("", null, null, null, null, sortOverride)));
    }
    return new MenuColumn(heading, List.copyOf(entries));
  }

  protected static String findMatchingCategoryId(
      String label, String searchKeyword, List<CategoryResponse> liveCategories) {
    if (liveCategories == null || liveCategories.isEmpty()) {
      return null;
    }
    String lowerKeyword = searchKeyword == null ? "" : searchKeyword.toLowerCase(Locale.ROOT);
    String lowerLabel = label == null ? "" : label.toLowerCase(Locale.ROOT);
    for (CategoryResponse category : liveCategories) {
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

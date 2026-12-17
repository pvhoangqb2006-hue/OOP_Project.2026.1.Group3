package group3.web.catalog.taxonomy;

import group3.presentation.contract.catalog.CategoryResponse;
import group3.web.catalog.taxonomy.TaxonomyModels.EditorialCampaign;
import group3.web.catalog.taxonomy.TaxonomyModels.FilterQuery;
import group3.web.catalog.taxonomy.TaxonomyModels.MenuColumn;
import java.util.List;

public final class SaleDepartment extends StoreDepartment {
  private static final List<String> SIZES = List.of("XS", "S", "M", "L", "XL");

  public SaleDepartment() {
    super(
        "SALE",
        "Sale",
        "Sale",
        "Selected styles across all departments while stocks last",
        true);
  }

  @Override
  public List<MenuColumn> buildMegaMenu(List<CategoryResponse> liveCategories) {
    MenuColumn byDepartment =
        new MenuColumn(
            "Sale by Department",
            List.of(
                categoryOrKeywordEntry("Ladies Sale", "Ladies", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry("Men Sale", "Men", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry("Divided Sale", "Divided", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry("Kids & Baby Sale", "Kids", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry("Sport Sale", "Sport", "PRICE_ASC", liveCategories),
                sortEntry("View All Sale", "PRICE_ASC")));

    MenuColumn byProductGroup =
        new MenuColumn(
            "Sale by Clothing Type",
            List.of(
                categoryOrKeywordEntry("Tops & Knitwear", "Shirt", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry(
                    "Dresses & Full Body", "Dress", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry(
                    "Trousers & Jeans", "Trousers", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry("Jackets & Coats", "Jacket", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry("Shoes & Bags", "Shoes", "PRICE_ASC", liveCategories),
                categoryOrKeywordEntry("Accessories", "Accessories", "PRICE_ASC", liveCategories)));

    MenuColumn curatedEdits =
        new MenuColumn(
            "Curated Sale Edits",
            List.of(
                sortEntry("Value Picks First", "PRICE_ASC"),
                sortEntry("Most Popular Picks", "BEST_SELLING"),
                sortEntry("Recently Added", "NEWEST")));

    return List.of(
        byDepartment,
        byProductGroup,
        curatedEdits,
        liveCategoriesColumn("Sale by Category", "PRICE_ASC", liveCategories, 8));
  }

  @Override
  public FilterQuery defaultFilter(List<CategoryResponse> liveCategories) {
    return new FilterQuery("", null, null, null, null, "PRICE_ASC");
  }

  @Override
  public EditorialCampaign spotlightCampaign(List<CategoryResponse> liveCategories) {
    return new EditorialCampaign(
        "SEASONAL SALE",
        "Selected styles across all departments",
        "Explore markdown essentials while stocks last.",
        "Explore Sale",
        "spotlight-card-warm",
        false,
        defaultFilter(liveCategories).toShopHref(code()));
  }

  @Override
  public List<String> sizePresets() {
    return SIZES;
  }
}

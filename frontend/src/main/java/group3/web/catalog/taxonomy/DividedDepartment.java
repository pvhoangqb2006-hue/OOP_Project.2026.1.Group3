package group3.web.catalog.taxonomy;

import group3.presentation.contract.catalog.CategoryResponse;
import group3.web.catalog.taxonomy.TaxonomyModels.EditorialCampaign;
import group3.web.catalog.taxonomy.TaxonomyModels.FilterQuery;
import group3.web.catalog.taxonomy.TaxonomyModels.MenuColumn;
import java.util.List;

public final class DividedDepartment extends StoreDepartment {
  private static final List<String> SIZES = List.of("XS", "S", "M", "L", "XL");

  public DividedDepartment() {
    super(
        "DIVIDED",
        "Divided",
        "Divided",
        "Youth streetwear, hoodies & denim",
        false);
  }

  @Override
  public List<MenuColumn> buildMegaMenu(List<CategoryResponse> liveCategories) {
    MenuColumn streetwear =
        new MenuColumn(
            "Trending Streetwear",
            List.of(
                categoryOrKeywordEntry("Hoodies & Sweatshirts", "Hoodie", null, liveCategories),
                categoryOrKeywordEntry("Graphic T-shirts", "T-shirt", null, liveCategories),
                categoryOrKeywordEntry("Dresses & Skirts", "Dress", null, liveCategories),
                categoryOrKeywordEntry("Denim & Cargo Trousers", "Jeans", null, liveCategories),
                categoryOrKeywordEntry("Outerwear & Jackets", "Jacket", null, liveCategories)));

    MenuColumn accessories =
        new MenuColumn(
            "Accessories & Footwear",
            List.of(
                categoryOrKeywordEntry("Sneakers & Boots", "Sneakers", null, liveCategories),
                categoryOrKeywordEntry("Mini Bags", "Bag", null, liveCategories),
                categoryOrKeywordEntry("Beanies & Caps", "Cap", null, liveCategories),
                categoryOrKeywordEntry("Sunglasses", "Sunglasses", null, liveCategories)));

    MenuColumn edits =
        new MenuColumn(
            "Edit by Sort",
            List.of(
                sortEntry("New Arrivals", "NEWEST"),
                sortEntry("Hot Hits", "BEST_SELLING"),
                sortEntry("All Divided", null)));

    return List.of(streetwear, accessories, edits, sizeColumn("Shop by Size", SIZES, null));
  }

  @Override
  public FilterQuery defaultFilter(List<CategoryResponse> liveCategories) {
    return categoryOrKeywordEntry("Divided", "Divided", "BEST_SELLING", liveCategories).filter();
  }

  @Override
  public EditorialCampaign spotlightCampaign(List<CategoryResponse> liveCategories) {
    return new EditorialCampaign(
        "DIVIDED",
        "Streetwear energy & relaxed denim",
        "Oversized hoodies, cropped tees, and off-duty staples.",
        "Shop Divided",
        "spotlight-card-warm",
        false,
        defaultFilter(liveCategories).toShopHref(code()));
  }

  @Override
  public List<String> sizePresets() {
    return SIZES;
  }
}

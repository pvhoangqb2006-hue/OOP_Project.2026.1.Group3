package group3.frontend.domain.catalog;

import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.domain.catalog.TaxonomyModels.EditorialCampaign;
import group3.frontend.domain.catalog.TaxonomyModels.MenuColumn;
import java.util.List;

public final class SportDepartment extends StoreDepartment {
  private static final List<String> SIZES = List.of("XS", "S", "M", "L", "XL");

  public SportDepartment() {
    super(
        "SPORT",
        "Sport",
        "Sport",
        "H&M Move training, running & activewear",
        false);
  }

  @Override
  public List<MenuColumn> buildMegaMenu(List<Category> liveCategories) {
    MenuColumn activewear =
        new MenuColumn(
            "Activewear",
            List.of(
                categoryOrKeywordEntry("Sport Tops & Tees", "Sport", null, liveCategories),
                categoryOrKeywordEntry("Hoodies & Running Jackets", "Jacket", null, liveCategories),
                categoryOrKeywordEntry("Leggings & Tights", "Tights", null, liveCategories),
                categoryOrKeywordEntry("Sport Shorts", "Shorts", null, liveCategories),
                categoryOrKeywordEntry("Sports Bras", "Bra", null, liveCategories)));

    MenuColumn gear =
        new MenuColumn(
            "Footwear & Gear",
            List.of(
                categoryOrKeywordEntry("Running Sneakers", "Sneakers", null, liveCategories),
                categoryOrKeywordEntry("Sport Socks", "Socks", null, liveCategories),
                categoryOrKeywordEntry("Gym Bags", "Bag", null, liveCategories),
                categoryOrKeywordEntry("Swimwear", "Swimwear", null, liveCategories)));

    MenuColumn edits =
        new MenuColumn(
            "Shop by Sort",
            List.of(
                sortEntry("Best Selling Sport", "BEST_SELLING"),
                sortEntry("Newest Drops", "NEWEST")));

    return List.of(activewear, gear, edits, sizeColumn("Shop by Size", SIZES, null));
  }

  @Override
  public CatalogFilter defaultFilter(List<Category> liveCategories) {
    return categoryOrKeywordEntry("Sport", "Sport", "BEST_SELLING", liveCategories).filter();
  }

  @Override
  public EditorialCampaign spotlightCampaign() {
    return new EditorialCampaign(
        "SPORT · MOVE",
        "Breathable performance layers",
        "Functional tops, leggings, and lightweight training essentials.",
        "Shop Sport",
        "spotlight-card-dark",
        true);
  }

  @Override
  public List<String> sizePresets() {
    return SIZES;
  }
}

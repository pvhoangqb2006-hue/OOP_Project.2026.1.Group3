package group3.web.catalog.taxonomy;

import group3.presentation.contract.catalog.CategoryResponse;
import group3.web.catalog.taxonomy.TaxonomyModels.EditorialCampaign;
import group3.web.catalog.taxonomy.TaxonomyModels.FilterQuery;
import group3.web.catalog.taxonomy.TaxonomyModels.MenuColumn;
import java.util.List;

public final class LadiesDepartment extends StoreDepartment {
  private static final List<String> SIZES = List.of("XS", "S", "M", "L", "XL", "XXL");
  private static final List<String> COLORS =
      List.of("Black", "Off White", "Beige", "Light Pink", "Dark Blue", "Red", "Khaki green");

  public LadiesDepartment() {
    super(
        "LADIES",
        "Ladies",
        "Ladieswear",
        "Dresses, tailoring, knitwear & lingerie",
        false);
  }

  @Override
  public List<MenuColumn> buildMegaMenu(List<CategoryResponse> liveCategories) {
    MenuColumn clothing =
        new MenuColumn(
            "Clothing",
            List.of(
                categoryOrKeywordEntry("Dresses", "Dress", null, liveCategories),
                categoryOrKeywordEntry("Tops & T-shirts", "Top", null, liveCategories),
                categoryOrKeywordEntry("Blouses & Shirts", "Shirt", null, liveCategories),
                categoryOrKeywordEntry("Sweaters & Cardigans", "Sweater", null, liveCategories),
                categoryOrKeywordEntry("Jackets & Coats", "Jacket", null, liveCategories),
                categoryOrKeywordEntry("Trousers & Jeans", "Trousers", null, liveCategories),
                categoryOrKeywordEntry("Skirts & Shorts", "Skirt", null, liveCategories)));

    MenuColumn lingerieAndSwim =
        new MenuColumn(
            "Lingerie, Swim & Lounge",
            List.of(
                categoryOrKeywordEntry("Bras & Underwear", "Bra", null, liveCategories),
                categoryOrKeywordEntry("Nightwear & Pyjamas", "Nightwear", null, liveCategories),
                categoryOrKeywordEntry("Swimwear", "Swimwear", null, liveCategories),
                categoryOrKeywordEntry("Socks & Tights", "Tights", null, liveCategories)));

    MenuColumn shoesAndBags =
        new MenuColumn(
            "Shoes, Bags & Accessories",
            List.of(
                categoryOrKeywordEntry("Shoes & Heels", "Shoes", null, liveCategories),
                categoryOrKeywordEntry("Bags", "Bag", null, liveCategories),
                categoryOrKeywordEntry("Scarves & Hats", "Hat", null, liveCategories),
                categoryOrKeywordEntry("Jewelry & Sunglasses", "Jewellery", null, liveCategories)));

    return List.of(
        clothing,
        lingerieAndSwim,
        shoesAndBags,
        colorColumn("Shop by Color", COLORS, null));
  }

  @Override
  public FilterQuery defaultFilter(List<CategoryResponse> liveCategories) {
    return categoryOrKeywordEntry("Ladieswear", "Ladies", "NEWEST", liveCategories).filter();
  }

  @Override
  public EditorialCampaign spotlightCampaign(List<CategoryResponse> liveCategories) {
    return new EditorialCampaign(
        "LADIESWEAR",
        "Refined silhouettes for every day",
        "Tailored blazers, knitwear, dresses, and effortless essentials.",
        "Shop Ladies",
        "spotlight-card-dark",
        true,
        defaultFilter(liveCategories).toShopHref(code()));
  }

  @Override
  public List<String> sizePresets() {
    return SIZES;
  }
}

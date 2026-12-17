package group3.frontend.domain.catalog;

import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.domain.catalog.TaxonomyModels.EditorialCampaign;
import group3.frontend.domain.catalog.TaxonomyModels.MenuColumn;
import java.util.List;

public final class MenDepartment extends StoreDepartment {
  private static final List<String> SIZES =
      List.of("XS", "S", "M", "L", "XL", "XXL", "EU 40", "EU 42", "EU 44");
  private static final List<String> COLORS =
      List.of("Black", "White", "Dark Blue", "Grey", "Dark Grey", "Beige", "Dark Green");

  public MenDepartment() {
    super(
        "MEN",
        "Men",
        "Menswear",
        "Shirts, denim, outerwear & modern essentials",
        false);
  }

  @Override
  public List<MenuColumn> buildMegaMenu(List<Category> liveCategories) {
    MenuColumn clothing =
        new MenuColumn(
            "Clothing",
            List.of(
                categoryOrKeywordEntry("T-shirts & Tops", "T-shirt", null, liveCategories),
                categoryOrKeywordEntry("Shirts & Polos", "Shirt", null, liveCategories),
                categoryOrKeywordEntry("Hoodies & Sweaters", "Hoodie", null, liveCategories),
                categoryOrKeywordEntry("Jackets & Blazers", "Jacket", null, liveCategories),
                categoryOrKeywordEntry("Trousers", "Trousers", null, liveCategories),
                categoryOrKeywordEntry("Jeans", "Jeans", null, liveCategories),
                categoryOrKeywordEntry("Shorts", "Shorts", null, liveCategories)));

    MenuColumn essentials =
        new MenuColumn(
            "Essentials & Shoes",
            List.of(
                categoryOrKeywordEntry("Underwear", "Underwear", null, liveCategories),
                categoryOrKeywordEntry("Swimwear", "Swimwear", null, liveCategories),
                categoryOrKeywordEntry("Socks", "Socks", null, liveCategories),
                categoryOrKeywordEntry("Sneakers & Boots", "Sneakers", null, liveCategories)));

    MenuColumn accessories =
        new MenuColumn(
            "Bags & Accessories",
            List.of(
                categoryOrKeywordEntry("Bags", "Bag", null, liveCategories),
                categoryOrKeywordEntry("Caps & Hats", "Cap", null, liveCategories),
                categoryOrKeywordEntry("Belts & Gloves", "Belt", null, liveCategories),
                categoryOrKeywordEntry("Sunglasses", "Sunglasses", null, liveCategories)));

    return List.of(
        clothing,
        essentials,
        accessories,
        colorColumn("Shop by Color", COLORS, null));
  }

  @Override
  public CatalogFilter defaultFilter(List<Category> liveCategories) {
    return categoryOrKeywordEntry("Menswear", "Men", "NEWEST", liveCategories).filter();
  }

  @Override
  public EditorialCampaign spotlightCampaign() {
    return new EditorialCampaign(
        "MENSWEAR",
        "Clean lines & everyday tailoring",
        "Crisp cotton shirts, relaxed denim, and structured layers.",
        "Shop Men",
        "spotlight-card-warm",
        false);
  }

  @Override
  public List<String> sizePresets() {
    return SIZES;
  }
}

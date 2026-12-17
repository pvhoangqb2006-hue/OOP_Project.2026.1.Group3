package group3.frontend.domain.catalog;

import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.domain.catalog.TaxonomyModels.EditorialCampaign;
import group3.frontend.domain.catalog.TaxonomyModels.MenuColumn;
import group3.frontend.domain.catalog.TaxonomyModels.MenuEntry;
import java.util.List;

public final class KidsDepartment extends StoreDepartment {
  private static final List<String> SIZES =
      List.of("68 cm", "86 cm", "104 cm", "122 cm", "140 cm", "158 cm");

  public KidsDepartment() {
    super(
        "KIDS",
        "Kids & Baby",
        "Baby/Children",
        "Baby sizes 50–98 & children 92–170",
        false);
  }

  @Override
  public List<MenuColumn> buildMegaMenu(List<Category> liveCategories) {
    MenuColumn byAge =
        new MenuColumn(
            "By Age & Size",
            List.of(
                new MenuEntry(
                    "Baby Sizes (56–98 cm)",
                    new CatalogFilter("", null, null, null, null, "68 cm", null, null)),
                new MenuEntry(
                    "Kids Sizes (92–140 cm)",
                    new CatalogFilter("", null, null, null, null, "110 cm", null, null)),
                new MenuEntry(
                    "Older Kids (134–170 cm)",
                    new CatalogFilter("", null, null, null, null, "146 cm", null, null)),
                categoryOrKeywordEntry("All Kids & Baby", "Kids", null, liveCategories)));

    MenuColumn clothing =
        new MenuColumn(
            "Clothing",
            List.of(
                categoryOrKeywordEntry("Tops & T-shirts", "Top", null, liveCategories),
                categoryOrKeywordEntry("Sweaters & Hoodies", "Sweater", null, liveCategories),
                categoryOrKeywordEntry("Trousers & Jeans", "Trousers", null, liveCategories),
                categoryOrKeywordEntry("Dresses & Jumpsuits", "Dress", null, liveCategories),
                categoryOrKeywordEntry("Outerwear", "Jacket", null, liveCategories),
                categoryOrKeywordEntry("Pyjamas & Swimwear", "Pyjama", null, liveCategories)));

    MenuColumn footwear =
        new MenuColumn(
            "Shoes & Accessories",
            List.of(
                categoryOrKeywordEntry("Kids Shoes", "Shoes", null, liveCategories),
                categoryOrKeywordEntry("Socks & Tights", "Socks", null, liveCategories),
                categoryOrKeywordEntry("Hats, Gloves & Bags", "Hat", null, liveCategories)));

    return List.of(byAge, clothing, footwear, sizeColumn("Height Sizes", SIZES, null));
  }

  @Override
  public CatalogFilter defaultFilter(List<Category> liveCategories) {
    return categoryOrKeywordEntry("Kids & Baby", "Kids", "NEWEST", liveCategories).filter();
  }

  @Override
  public EditorialCampaign spotlightCampaign() {
    return new EditorialCampaign(
        "KIDS & BABY",
        "Playful everyday layers",
        "Soft organic cotton from newborn to youth sizes.",
        "Shop Kids & Baby",
        "spotlight-card-warm",
        false);
  }

  @Override
  public List<String> sizePresets() {
    return SIZES;
  }
}

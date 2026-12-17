package group3.web;

import group3.domain.catalog.ProductSort;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.CategoryResponse;
import group3.presentation.contract.common.MoneyResponse;
import group3.presentation.http.catalog.CatalogController;
import group3.presentation.http.recommendation.RecommendationController;
import group3.presentation.http.wishlist.WishlistController;
import group3.web.catalog.taxonomy.CatalogTaxonomyRegistry;
import group3.web.catalog.taxonomy.TaxonomyModels.DepartmentMenuView;
import group3.web.mvc.StorefrontRedirects;
import group3.web.tracking.StorefrontTracking;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
class CatalogPages {
  private final CatalogController catalog;
  private final WishlistController wishlist;
  private final StorefrontTracking tracking;
  private final RecommendationController recommendations;
  private final CatalogTaxonomyRegistry taxonomy;

  CatalogPages(
      CatalogController catalog,
      WishlistController wishlist,
      StorefrontTracking tracking,
      RecommendationController recommendations,
      CatalogTaxonomyRegistry taxonomy) {
    this.catalog = catalog;
    this.wishlist = wishlist;
    this.tracking = tracking;
    this.recommendations = recommendations;
    this.taxonomy = taxonomy;
  }

  @GetMapping({"/", "/shop", "/index.html"})
  String shop(@RequestParam Map<String, String> filters, Model model) {
    List<CategoryResponse> categories = catalog.categories().items();
    ProductSort sort = parseSort(filters.get("sort"));
    var page =
        catalog.list(
            12,
            filters.get("cursor"),
            filters.get("category"),
            filters.get("q"),
            filters.get("brand"),
            price(filters.get("min_price")),
            price(filters.get("max_price")),
            filters.get("size"),
            filters.get("color"),
            sort);

    DepartmentMenuView activeDept =
        taxonomy.findByCode(filters.get("dept")).map(dept -> dept.toMenuView(categories)).orElse(null);
    boolean editorialHome = isEditorialHome(filters);

    model.addAttribute("filters", filters);
    model.addAttribute("categories", categories);
    model.addAttribute("products", page.items());
    if (page.nextCursor() != null) {
      var next = UriComponentsBuilder.fromPath("/shop");
      filters.forEach(
          (k, v) -> {
            if (!"cursor".equals(k) && v != null && !v.isBlank()) {
              next.queryParam(k, v);
            }
          });
      model.addAttribute(
          "next", next.queryParam("cursor", page.nextCursor()).build().encode().toUriString());
    }
    tracking.impressions(page.items(), null);

    var picks = tracking.strip(() -> recommendations.home(4));
    var personal = tracking.strip(() -> recommendations.personalized(4));
    model.addAttribute("picks", picks);
    model.addAttribute("personal", personal);
    model.addAttribute("activeDept", activeDept);
    model.addAttribute("editorialHome", editorialHome);
    model.addAttribute("kaggleColors", taxonomy.kaggleColors());

    if (editorialHome) {
      List<DepartmentMenuView> spotlights = taxonomy.menuViews(categories);
      List<ArticleSummaryResponse> hotHits =
          catalog.list(4, null, null, null, null, null, null, null, null, ProductSort.BEST_SELLING).items();
      List<ArticleSummaryResponse> newArrivals =
          catalog.list(4, null, null, null, null, null, null, null, null, ProductSort.NEWEST).items();
      List<ArticleSummaryResponse> seasonalEdit =
          catalog.list(4, null, null, null, null, null, null, null, null, ProductSort.PRICE_ASC).items();
      model.addAttribute("spotlights", spotlights);
      model.addAttribute("hotHits", hotHits);
      model.addAttribute("newArrivals", newArrivals);
      model.addAttribute("seasonalEdit", seasonalEdit);
      tracking.impressions(hotHits, null);
      tracking.impressions(newArrivals, null);
      tracking.impressions(seasonalEdit, null);
    }
    return StoreLayout.page(model, "shop");
  }

  private static boolean isEditorialHome(Map<String, String> filters) {
    if (filters == null || filters.isEmpty()) {
      return true;
    }
    for (String key :
        List.of(
            "dept",
            "q",
            "category",
            "brand",
            "size",
            "color",
            "min_price",
            "max_price",
            "sort",
            "cursor")) {
      String value = filters.get(key);
      if (value != null && !value.isBlank()) {
        return false;
      }
    }
    return true;
  }

  private static ProductSort parseSort(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return ProductSort.valueOf(value.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ignored) {
      return null;
    }
  }

  private static BigDecimal price(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return new BigDecimal(value.strip());
    } catch (NumberFormatException ignored) {
      return null;
    }
  }

  @GetMapping("/favorites")
  String favorites(Model model) {
    return StoreLayout.page(model, "favorites");
  }

  @PostMapping("/favorite")
  String favorite(
      @RequestParam String id,
      @RequestParam boolean save,
      @RequestParam String back,
      RedirectAttributes redirect) {
    if (save) {
      wishlist.add(id);
    } else {
      wishlist.remove(id);
    }
    return "redirect:" + StorefrontRedirects.destination(back);
  }
}

@Component("display")
class StoreDisplay {
  public String money(MoneyResponse money) {
    if (money == null) {
      return "Price unavailable";
    }
    var formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("vi-VN"));
    formatter.setCurrency(Currency.getInstance(money.currency()));
    return formatter.format(new BigDecimal(money.amount()));
  }

  public String reason(String code) {
    return switch (code == null ? "" : code) {
      case "POPULAR" -> "Popular";
      case "BOUGHT_TOGETHER" -> "Often bought together";
      case "SIMILAR_CATEGORY" -> "Similar style";
      case "SAME_BRAND" -> "Same brand";
      case "MATCHES_INTEREST" -> "Matches your taste";
      case "SAME_COLOR" -> "Matching color";
      default -> code == null ? "" : code.replace('_', ' ').toLowerCase(Locale.ROOT);
    };
  }

  public String key() {
    return UUID.randomUUID().toString();
  }
}

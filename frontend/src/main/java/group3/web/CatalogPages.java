package group3.web;

import group3.application.catalog.CatalogDirectory;
import group3.application.catalog.CatalogDirectory.Branch;
import group3.application.catalog.CatalogDirectory.Selection;
import group3.application.catalog.CatalogQuery;
import group3.application.catalog.CatalogService;
import group3.domain.catalog.ProductSort;
import group3.configuration.demo.DemoDataset;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.CatalogImageUrl;
import group3.presentation.contract.common.MoneyResponse;
import group3.presentation.contract.recommendation.RecommendationResponse;
import group3.application.recommendation.RecommendationService;
import group3.domain.recommendation.RecommendationPlacement;
import group3.presentation.http.wishlist.WishlistController;
import group3.shared.money.Money;
import group3.web.catalog.taxonomy.CatalogNavigation;
import group3.web.mvc.StorefrontRedirects;
import group3.web.tracking.StorefrontTracking;
import group3.web.view.StoreLayoutView;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class CatalogPages {
  private final CatalogService catalog;
  private final WishlistController wishlist;
  private final StorefrontTracking tracking;
  private final RecommendationService recommendations;

  CatalogPages(
      CatalogService catalog,
      WishlistController wishlist,
      StorefrontTracking tracking,
      RecommendationService recommendations) {
    this.catalog = catalog;
    this.wishlist = wishlist;
    this.tracking = tracking;
    this.recommendations = recommendations;
  }

  private static final int HOME_RAIL_LIMIT = 30;
  private static final int COLLECTION_PAGE_SIZE = 30;
  private static final BigDecimal PRICE_SLIDER_STEP = BigDecimal.valueOf(1000);

  private static final List<String> FILTERS = List.of(
      "dept", "index", "group", "category", "style", "pattern", "q", "brand", "size", "color",
      "min_price", "max_price", "sort");

  @GetMapping({"/", "/shop", "/index.html"})
  String shop(@RequestParam Map<String, String> params,
      @ModelAttribute(value = "layout", binding = false) StoreLayoutView layout, Model model) {
    var filters = new LinkedHashMap<String, String>();
    for (String key : FILTERS) {
      String value = params.get(key);
      if (value != null && !value.isBlank()) filters.put(key, value.strip());
    }
    var navigation = layout.navigation();
    var branch = new Branch(filters.get("dept"), filters.get("index"), filters.get("group"),
        filters.get("style"), filters.get("pattern"));
    var selection = navigation.directory().select(branch);
    var query = new CatalogQuery(filters.get("q"), filters.get("category"), filters.get("brand"),
        price(filters.get("min_price")), price(filters.get("max_price")), filters.get("size"),
        filters.get("color"), parseSort(filters.get("sort")));
    var page = catalog.page(query, params.get("cursor"), COLLECTION_PAGE_SIZE, selection);
    var products = page.items().stream().map(ArticleSummaryResponse::of).toList();
    boolean editorialHome = filters.isEmpty() && params.get("cursor") == null;
    var crumbs = navigation.breadcrumbs(filters);
    model.addAttribute("filters", filters);
    model.addAttribute("crumbs", crumbs);
    model.addAttribute("options", navigation.options(filters));
    model.addAttribute("priceCeiling", priceCeiling(navigation.directory(), query));
    model.addAttribute("products", products);
    model.addAttribute("total", page.total());
    model.addAttribute("editorialHome", editorialHome);
    if (page.nextCursor() != null) {
      var next = new LinkedHashMap<>(filters);
      next.put("cursor", page.nextCursor());
      model.addAttribute("next", CatalogNavigation.href(next));
    }
    tracking.impressions(products, null);

    if (editorialHome) {
      var representatives = selection.representativeArticleIds();
      var hotHits = tracking.strip(() -> RecommendationResponse.of(recommendations.recommendForHome(
          RecommendationPlacement.HOME, HOME_RAIL_LIMIT, representatives)));
      var picks = tracking.strip(() -> RecommendationResponse.of(recommendations.recommendForHome(
          RecommendationPlacement.PERSONALIZED, HOME_RAIL_LIMIT, representatives)));
      model.addAttribute("hotHits", hotHits);
      if (hotHits == null || hotHits.items().isEmpty()) {
        model.addAttribute("popularFallback", rail(ProductSort.BEST_SELLING, selection));
      }
      model.addAttribute("newArrivals", rail(ProductSort.NEWEST, selection));
      model.addAttribute("seasonalEdit", rail(ProductSort.PRICE_ASC, selection));
      model.addAttribute("picks", picks);
    }
    return StoreLayout.page(model, "shop");
  }

  private List<ArticleSummaryResponse> rail(ProductSort sort,
      Selection selection) {
    var query = new CatalogQuery(null, null, null, null, null, null, null, sort);
    var items = catalog.page(query, null, HOME_RAIL_LIMIT, selection).items().stream()
        .map(ArticleSummaryResponse::of).toList();
    tracking.impressions(items, null);
    return items;
  }

  private static String priceCeiling(CatalogDirectory directory, CatalogQuery query) {
    BigDecimal ceiling = directory.entries().stream().map(CatalogDirectory.Entry::price)
        .max(BigDecimal::compareTo).orElse(PRICE_SLIDER_STEP);
    if (query.minPrice() != null) ceiling = ceiling.max(query.minPrice().amount());
    if (query.maxPrice() != null) ceiling = ceiling.max(query.maxPrice().amount());
    return ceiling.max(PRICE_SLIDER_STEP).setScale(-3, RoundingMode.CEILING).toPlainString();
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

  private static Money price(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return new Money(new BigDecimal(value.strip()), "VND");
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
  private final Optional<DemoDataset> dataset;
  private final CatalogImageUrl catalogImages;

  StoreDisplay(Optional<DemoDataset> dataset, CatalogImageUrl catalogImages) {
    this.dataset = dataset;
    this.catalogImages = catalogImages;
  }

  public String imageUrl(String url, boolean thumbnail) {
    return dataset.map(source -> source.browserImage(url))
        .orElseGet(() -> catalogImages.browserImage(url, thumbnail));
  }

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

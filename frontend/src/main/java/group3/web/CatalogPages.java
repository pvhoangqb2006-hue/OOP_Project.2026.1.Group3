package group3.web;

import group3.domain.catalog.ProductSort;
import group3.presentation.contract.common.MoneyResponse;
import group3.presentation.http.catalog.CatalogController;
import group3.presentation.http.recommendation.RecommendationController;
import group3.presentation.http.wishlist.WishlistController;
import group3.web.tracking.StorefrontTracking;
import group3.web.mvc.StorefrontRedirects;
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

    CatalogPages(CatalogController catalog, WishlistController wishlist, StorefrontTracking tracking, RecommendationController recommendations) {
        this.catalog = catalog;
        this.wishlist = wishlist;
        this.tracking = tracking;
        this.recommendations = recommendations;
    }

    @GetMapping({"/", "/shop", "/index.html"})
    String shop(@RequestParam Map<String,String> filters, Model model) {
        var sort = filters.getOrDefault("sort", "");
        var page = catalog.list(12, filters.get("cursor"), filters.get("category"), filters.get("q"),
                filters.get("brand"), price(filters.get("min_price")), price(filters.get("max_price")),
                filters.get("size"), filters.get("color"), sort.isBlank() ? null : ProductSort.valueOf(sort));
        model.addAttribute("filters", filters);
        model.addAttribute("categories", catalog.categories().items());
        model.addAttribute("products", page.items());
        if (page.nextCursor() != null) {
            var next = UriComponentsBuilder.fromPath("/shop");
            filters.forEach((k,v) -> { if (!k.equals("cursor") && !v.isBlank()) next.queryParam(k, v); });
            model.addAttribute("next", next.queryParam("cursor", page.nextCursor()).build().encode().toUriString());
        }
        tracking.impressions(page.items(), null);
        model.addAttribute("picks", tracking.strip(() -> recommendations.home(4)));
        model.addAttribute("personal", tracking.strip(() -> recommendations.personalized(4)));
        return StoreLayout.page(model, "shop");
    }

    private BigDecimal price(String value) {
        return value == null || value.isBlank() ? null : new BigDecimal(value);
    }

    @GetMapping("/favorites")
    String favorites(Model model) { return StoreLayout.page(model, "favorites"); }

    @PostMapping("/favorite")
    String favorite(@RequestParam String id, @RequestParam boolean save, @RequestParam String back, RedirectAttributes redirect) {
        if (save) wishlist.add(id); else wishlist.remove(id);
        return "redirect:" + StorefrontRedirects.destination(back);
    }
}

@Component("display")
class StoreDisplay {
    public String money(MoneyResponse money) {
        if (money == null) return "Price unavailable";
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
            default -> code == null ? "" : code.replace('_', ' ').toLowerCase(Locale.ROOT);
        };
    }

    public String key() { return UUID.randomUUID().toString(); }
}

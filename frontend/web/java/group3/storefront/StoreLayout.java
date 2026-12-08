package group3.storefront;

import group3.application.cart.CartService;
import group3.domain.account.Role;
import group3.presentation.contract.account.UserResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.http.account.AccountController;
import group3.presentation.http.wishlist.WishlistController;
import group3.shared.exception.AppException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.AuthenticationException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@ControllerAdvice(basePackageClasses = StoreLayout.class)
@Order(0)
class StoreLayout {
    private final AccountController accounts;
    private final CartService carts;
    private final WishlistController wishlist;
    private final StoreTracking tracking;

    StoreLayout(AccountController accounts, CartService carts, WishlistController wishlist, StoreTracking tracking) {
        this.accounts = accounts;
        this.carts = carts;
        this.wishlist = wishlist;
        this.tracking = tracking;
    }

    @ModelAttribute
    void layout(HttpServletRequest request, HttpServletResponse response, Model model) {
        var session = accounts.session(request, response);
        tracking.finishDetail(request.getSession(), request);
        if (!request.getMethod().equals("GET")) return;
        UserResponse user = Boolean.TRUE.equals(session.get("authenticated")) ? accounts.me() : null;
        boolean shopper = user == null || user.role() == Role.CUSTOMER;
        var saved = shopper ? wishlist.list().items() : List.<ArticleSummaryResponse>of();
        model.addAttribute("user", user);
        model.addAttribute("shopper", shopper);
        model.addAttribute("saved", saved);
        model.addAttribute("savedIds", saved.stream().map(ArticleSummaryResponse::articleId).collect(Collectors.toSet()));
        model.addAttribute("basket", shopper ? carts.viewCart() : null);
        model.addAttribute("path", request.getRequestURI());
        model.addAttribute("returnTo", request.getRequestURI()
                + (request.getQueryString() == null ? "" : "?" + request.getQueryString()));
    }

    static String page(Model model, String screen) {
        model.addAttribute("screen", screen);
        model.addAttribute("pages", switch (screen) {
            case "shop", "favorites", "product" -> "catalog";
            case "auth", "account" -> "account";
            default -> "commerce";
        });
        return "store";
    }

    // Form redirects are limited to storefront paths, including their current filters.
    static String destination(String value) {
        if (value == null || value.contains("\r") || value.contains("\n") || value.contains("\\")) return "/";
        String path = value.split("[?]", 2)[0];
        return Set.of("/", "/shop", "/product", "/favorites", "/cart", "/checkout", "/account", "/orders", "/order",
                "/refunds", "/register", "/login").contains(path) ? value : "/";
    }

    @ExceptionHandler({AppException.class, IllegalArgumentException.class, AuthenticationException.class})
    String formError(RuntimeException error, HttpServletRequest request, HttpServletResponse response, Model model) {
        response.setStatus(400);
        String message = error instanceof AuthenticationException ? "Email or password is incorrect." : error.getMessage();
        model.addAttribute("problem", message == null ? "Please review your entries and try again." : message);
        model.addAttribute("back", destination(request.getParameter("back")));
        return "problem";
    }
}

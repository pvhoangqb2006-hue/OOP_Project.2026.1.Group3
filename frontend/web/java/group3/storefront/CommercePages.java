package group3.storefront;

import group3.application.cart.CartService;
import group3.domain.account.Address;
import group3.domain.order.PaymentMethod;
import group3.presentation.contract.cart.CartResponse;
import group3.presentation.contract.cart.UpdateCartItemRequest;
import group3.presentation.contract.common.ReasonRequest;
import group3.presentation.contract.order.CheckoutRequest;
import group3.presentation.http.commerce.CommerceController;
import group3.presentation.http.recommendation.RecommendationController;
import group3.presentation.http.refund.RefundController;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class CommercePages {
    private final CommerceController commerce;
    private final CartService carts;
    private final RefundController refunds;
    private final RecommendationController recommendations;
    private final StoreTracking tracking;

    CommercePages(CommerceController commerce, CartService carts, RefundController refunds,
                  RecommendationController recommendations, StoreTracking tracking) {
        this.commerce = commerce;
        this.carts = carts;
        this.refunds = refunds;
        this.recommendations = recommendations;
        this.tracking = tracking;
    }

    @GetMapping("/cart")
    String cart(Model model) {
        var cart = CartResponse.of(carts.viewCart(), null);
        model.addAttribute("cart", cart);
        model.addAttribute("blocked", cart.lines().stream().anyMatch(line -> !line.purchasable()));
        model.addAttribute("cartPicks", tracking.strip(() -> recommendations.cart(4)));
        return StoreLayout.page(model, "cart");
    }

    @PostMapping("/cart/item")
    String update(@RequestParam String sku, @RequestParam int quantity, @RequestParam String revision,
                  @RequestParam String key, @RequestParam(required=false) Integer existing,
                  @RequestParam(defaultValue="/cart") String back, RedirectAttributes redirect) {
        if (existing != null) {
            // The base quantity and revision belong to the rendered form. Replaying
            // that form must send the same target with the same idempotency key.
            if (quantity < 1 || existing < 0 || existing + (long) quantity > 99)
                throw new IllegalArgumentException("Select a quantity between 1 and the available stock.");
            quantity += existing;
            redirect.addFlashAttribute("notice", "Added to your cart.");
        }
        if (quantity == 0) commerce.remove(sku, revision, key);
        else commerce.set(sku, new UpdateCartItemRequest(quantity), revision, key);
        return "redirect:" + StoreLayout.destination(back);
    }

    @GetMapping("/checkout")
    String checkout(Model model) {
        var cart = commerce.cart().getBody();
        model.addAttribute("cart", cart);
        model.addAttribute("blocked", cart.lines().isEmpty() || cart.quoteToken() == null ||
                cart.lines().stream().anyMatch(line -> !line.purchasable()));
        return StoreLayout.page(model, "checkout");
    }

    @PostMapping("/checkout")
    String place(@RequestParam String receiver, @RequestParam String phone, @RequestParam String street, @RequestParam String city,
                 @RequestParam PaymentMethod payment, @RequestParam(defaultValue="") String voucher, @RequestParam String quote,
                 @RequestParam String revision, @RequestParam String key, RedirectAttributes redirect) {
        var result = commerce.place(new CheckoutRequest(revision, quote, new Address(receiver, phone, street, city),
                payment, voucher.isBlank() ? null : voucher.strip()), key).getBody();
        redirect.addAttribute("id", result.orderId());
        return "redirect:/confirmation";
    }

    @GetMapping("/orders")
    String orders(@RequestParam(required=false) String cursor, Model model) {
        model.addAttribute("orders", commerce.orders(20, cursor));
        return StoreLayout.page(model, "orders");
    }

    @GetMapping({"/order", "/confirmation"})
    String order(@RequestParam String id, Model model) {
        model.addAttribute("order", commerce.order(id));
        return StoreLayout.page(model, "order");
    }

    @GetMapping("/refunds")
    String refunds(Model model) {
        model.addAttribute("refunds", refunds.mine().items());
        return StoreLayout.page(model, "refunds");
    }

    @PostMapping("/order/action")
    String orderAction(@RequestParam String id, @RequestParam String action, @RequestParam(defaultValue="") String reason,
                       RedirectAttributes redirect) {
        switch (action) {
            case "cancel" -> commerce.cancel(id);
            case "payment" -> commerce.pay(id);
            case "refund" -> {
                refunds.request(id, new ReasonRequest(reason));
                redirect.addFlashAttribute("notice", "Refund request submitted.");
            }
            default -> throw new IllegalArgumentException("Unknown order action.");
        }
        redirect.addAttribute("id", id);
        return "redirect:/order";
    }
}

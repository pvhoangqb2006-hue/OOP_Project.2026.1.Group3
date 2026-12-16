package group3.web.cart;

import group3.application.cart.CartService;
import group3.web.mvc.StorefrontRedirects;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class CartPageController {
  private final CartService carts;

  CartPageController(CartService carts) {
    this.carts = carts;
  }

  @PostMapping("/cart/item")
  String update(
      @RequestParam String sku,
      @RequestParam int quantity,
      @RequestParam String revision,
      @RequestParam String key,
      @RequestParam(required = false) Integer existing,
      @RequestParam(defaultValue = "/cart") String back,
      RedirectAttributes redirect) {
    var form = new CartItemForm(sku, quantity, revision, key, existing);
    int target = form.targetQuantity();
    long expectedRevision = form.expectedRevision();
    if (target == 0) {
      carts.removeFromCart(form.sku(), expectedRevision, form.key());
    } else {
      carts.setQuantity(form.sku(), target, expectedRevision, form.key());
    }
    if (form.addsToCart()) {
      redirect.addFlashAttribute("notice", "Added to your cart.");
    }
    return "redirect:" + StorefrontRedirects.destination(back);
  }
}

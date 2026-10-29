package group3.presentation.http.commerce;

import group3.application.cart.CartService;
import group3.application.order.OrderService;
import group3.domain.cart.Cart;
import group3.presentation.contract.cart.CartResponse;
import group3.presentation.contract.cart.UpdateCartItemRequest;
import group3.presentation.contract.common.PageResponse;
import group3.presentation.contract.order.CheckoutRequest;
import group3.presentation.contract.order.OrderResponse;
import group3.shared.exception.ValidationException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public final class CommerceController {
  private final CartService carts;
  private final OrderService orders;

  public CommerceController(CartService carts, OrderService orders) {
    this.carts = carts;
    this.orders = orders;
  }

  @GetMapping("/cart")
  public ResponseEntity<CartResponse> cart() {
    var result = carts.quotedCart();
    return ResponseEntity.ok()
        .eTag("" + result.cart().getRevision())
        .body(CartResponse.of(result.cart(), result.quote()));
  }

  @PutMapping("/cart/items/{skuId}")
  public ResponseEntity<CartResponse> set(
      @PathVariable String skuId,
      @RequestBody UpdateCartItemRequest input,
      @RequestHeader("If-Match") String revision,
      @RequestHeader("Idempotency-Key") String key) {
    Cart cart = carts.setQuantity(skuId, input.quantity(), revision(revision), key);
    return ResponseEntity.ok().eTag("" + cart.getRevision()).body(CartResponse.of(cart, null));
  }

  @DeleteMapping("/cart/items/{skuId}")
  public ResponseEntity<CartResponse> remove(
      @PathVariable String skuId,
      @RequestHeader("If-Match") String revision,
      @RequestHeader("Idempotency-Key") String key) {
    Cart cart = carts.removeFromCart(skuId, revision(revision), key);
    return ResponseEntity.ok().eTag("" + cart.getRevision()).body(CartResponse.of(cart, null));
  }

  @PostMapping("/orders")
  public ResponseEntity<OrderResponse> place(
      @RequestBody CheckoutRequest input, @RequestHeader("Idempotency-Key") String key) {
    if (input.address() == null || input.paymentMethod() == null)
      throw new ValidationException("INVALID_INPUT");
    return ResponseEntity.status(201)
        .body(
            OrderResponse.of(
                orders.placeOrder(
                    input.quoteToken(),
                    revision(input.expectedCartRevision()),
                    input.address(),
                    input.paymentMethod(),
                    input.voucherCode(),
                    key)));
  }

  @GetMapping("/orders")
  public PageResponse<OrderResponse> orders() {
    return new PageResponse<>(orders.viewOrders().stream().map(OrderResponse::of).toList(), null);
  }

  @GetMapping("/orders/{id}")
  public OrderResponse order(@PathVariable String id) {
    return OrderResponse.of(orders.viewOrderDetails(id));
  }

  @PostMapping("/orders/{id}/cancel")
  public OrderResponse cancel(@PathVariable String id) {
    orders.cancelOrder(id);
    return OrderResponse.of(orders.viewOrderDetails(id));
  }

  private long revision(String value) {
    if (value == null) throw new ValidationException("INVALID_REVISION");
    String text = value.replace("\"", "");
    if (!text.matches("[0-9]+")) throw new ValidationException("INVALID_REVISION");
    try {
      return Long.parseLong(text);
    } catch (NumberFormatException e) {
      throw new ValidationException("INVALID_REVISION");
    }
  }
}

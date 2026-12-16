package group3.web.cart;

import group3.domain.cart.Cart;
import group3.presentation.http.commerce.CartRevision;

record CartItemForm(String sku, int quantity, String revision, String key, Integer existing) {
  boolean addsToCart() {
    return existing != null;
  }

  int targetQuantity() {
    if (existing == null) return quantity;

    // Replaying a form must submit the same target for its original revision and key.
    long target = (long) existing + quantity;
    if (quantity < 1 || existing < 0 || target > Cart.MAX_QUANTITY) {
      throw new IllegalArgumentException("Select a quantity between 1 and the available stock.");
    }
    return (int) target;
  }

  long expectedRevision() {
    return CartRevision.parseIfMatch(revision);
  }
}

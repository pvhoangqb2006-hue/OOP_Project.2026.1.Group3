package group3.domain.cart;

import group3.domain.catalog.ProductVariant;
import group3.shared.money.Money;

public class CartItem implements java.io.Serializable {

  private final ProductVariant variant;
  private int quantity;

  CartItem(ProductVariant variant, int quantity) {
    this.variant = variant;
    this.quantity = quantity;
  }

  void setQuantity(int quantity) {
    this.quantity = quantity;
  }

  public Money getSubtotal() {
    return variant.getProduct().getPrice().times(quantity);
  }

  public ProductVariant getVariant() {
    return variant;
  }

  public int getQuantity() {
    return quantity;
  }
}

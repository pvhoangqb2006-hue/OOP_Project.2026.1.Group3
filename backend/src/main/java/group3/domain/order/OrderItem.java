package group3.domain.order;

import group3.domain.catalog.ProductVariant;
import group3.shared.money.Money;

public class OrderItem implements java.io.Serializable {

  private final ProductVariant variant;
  private final String productName;
  private final Money unitPrice;
  private final int quantity;

  OrderItem(ProductVariant variant, int quantity) {
    this.variant = variant;
    this.productName = variant.getProduct().getName();
    this.unitPrice = variant.getProduct().getPrice();
    this.quantity = quantity;
  }

  public Money getSubtotal() {
    return unitPrice.times(quantity);
  }

  public ProductVariant getVariant() {
    return variant;
  }

  public String getProductName() {
    return productName;
  }

  public Money getUnitPrice() {
    return unitPrice;
  }

  public int getQuantity() {
    return quantity;
  }
}

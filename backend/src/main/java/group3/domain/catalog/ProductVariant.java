package group3.domain.catalog;

import group3.domain.common.BaseEntity;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;

public class ProductVariant extends BaseEntity {

  private final Product product;
  private final String size;
  private final String color;
  private int stock;
  private long revision;

  public long getRevision() {
    return revision;
  }

  ProductVariant(Product product, String size, String color, int stock) {
    super();
    this.product = product;
    this.size = size;
    this.color = color;
    this.stock = Guard.notNegative(stock, "Số lượng tồn kho");
  }

  public boolean isInStock() {
    return product.isOnSale() && stock > 0;
  }

  public void checkCanSell(int quantity) {
    if (!product.isOnSale()) {
      throw new BusinessRuleException("Sản phẩm " + product.getName() + " hiện không bán");
    }
    if (quantity > stock) {
      throw new BusinessRuleException(getLabel() + " chỉ còn " + stock + " sản phẩm");
    }
  }

  public void increaseStock(int quantity) {
    stock = Math.addExact(stock, Guard.positive(quantity, "Số lượng"));
    revision++;
  }

  public void decreaseStock(int quantity) {
    Guard.positive(quantity, "Số lượng");
    if (quantity > stock) {
      throw new BusinessRuleException(getLabel() + " chỉ còn " + stock + " sản phẩm");
    }
    stock -= quantity;
    revision++;
  }

  void setStock(int quantity) {
    stock = Guard.notNegative(quantity, "Số lượng tồn kho");
    revision++;
  }

  public String getLabel() {
    return product.getName() + " (" + size + " - " + color + ")";
  }

  public Product getProduct() {
    return product;
  }

  public String getSize() {
    return size;
  }

  public String getColor() {
    return color;
  }

  public int getStock() {
    return stock;
  }

  @Override
  public String toString() {
    return getLabel();
  }
}

package group3.domain.catalog;

import group3.shared.money.Money;
import group3.shared.text.TextUtil;

public class ProductFilter {

  private Category category;
  private Money minPrice;
  private Money maxPrice;
  private String brand;
  private String size;
  private String color;

  public ProductFilter category(Category category) {
    this.category = category;
    return this;
  }

  public ProductFilter priceBetween(Money minPrice, Money maxPrice) {
    this.minPrice = minPrice;
    this.maxPrice = maxPrice;
    return this;
  }

  public ProductFilter brand(String brand) {
    this.brand = brand;
    return this;
  }

  public ProductFilter size(String size) {
    this.size = size;
    return this;
  }

  public ProductFilter color(String color) {
    this.color = color;
    return this;
  }

  public boolean matches(Product product) {
    if (category != null && !category.equals(product.getCategory())) {
      return false;
    }
    if (minPrice != null && product.getPrice().isLessThan(minPrice)) {
      return false;
    }
    if (maxPrice != null && maxPrice.isLessThan(product.getPrice())) {
      return false;
    }
    if (brand != null && !brand.equalsIgnoreCase(product.getBrand())) {
      return false;
    }
    return product.getVariants().stream().anyMatch(this::matchesVariant);
  }

  private boolean matchesVariant(ProductVariant variant) {
    boolean sizeOk = size == null || size.equalsIgnoreCase(variant.getSize());
    boolean colorOk =
        color == null || TextUtil.normalize(color).equals(TextUtil.normalize(variant.getColor()));
    return sizeOk && colorOk;
  }
}

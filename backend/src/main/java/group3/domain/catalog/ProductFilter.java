package group3.domain.catalog;

import group3.shared.money.Money;
import group3.shared.text.TextUtil;

/**
 * Bộ lọc sản phẩm có thể cấu hình nối tiếp các điều kiện. Điều kiện null được bỏ qua; kích cỡ và màu phải
 * khớp trên cùng một biến thể.
 */
public class ProductFilter {
  // Danh mục sản phẩm hoặc điều kiện lọc danh mục.
  private Category category;
  // Cận dưới của giá, null nếu không giới hạn.
  private Money minPrice;
  // Cận trên của giá, null nếu không giới hạn.
  private Money maxPrice;
  // Thương hiệu của sản phẩm hoặc điều kiện lọc thương hiệu.
  private String brand;
  // Kích cỡ biến thể hoặc điều kiện lọc kích cỡ.
  private String size;
  // Màu biến thể hoặc điều kiện lọc màu.
  private String color;

  /**
   * Đặt điều kiện danh mục và trả chính bộ lọc để cấu hình nối tiếp.
   */
  public ProductFilter category(Category category) {
    this.category = category;
    return this;
  }

  /**
   * Đặt cận dưới/cận trên của giá; cận null không giới hạn phía tương ứng.
   */
  public ProductFilter priceBetween(Money minPrice, Money maxPrice) {
    this.minPrice = minPrice;
    this.maxPrice = maxPrice;
    return this;
  }

  /**
   * Đặt điều kiện thương hiệu và trả bộ lọc hiện tại.
   */
  public ProductFilter brand(String brand) {
    this.brand = brand;
    return this;
  }

  /**
   * Đặt điều kiện kích cỡ biến thể và trả bộ lọc hiện tại.
   */
  public ProductFilter size(String size) {
    this.size = size;
    return this;
  }

  /**
   * Đặt điều kiện màu biến thể và trả bộ lọc hiện tại.
   */
  public ProductFilter color(String color) {
    this.color = color;
    return this;
  }

  /**
   * Kiểm tra danh mục, khoảng giá, thương hiệu và sự tồn tại của biến thể khớp kích cỡ/màu.
   */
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

  /**
   * Kiểm tra kích cỡ không phân biệt hoa/thường và màu theo văn bản đã bỏ dấu.
   */
  private boolean matchesVariant(ProductVariant variant) {
    boolean sizeOk = size == null || size.equalsIgnoreCase(variant.getSize());
    boolean colorOk =
        color == null || TextUtil.normalize(color).equals(TextUtil.normalize(variant.getColor()));
    return sizeOk && colorOk;
  }
}

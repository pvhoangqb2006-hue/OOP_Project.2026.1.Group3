package group3.application.catalog;

import group3.domain.catalog.Product;
import group3.domain.catalog.ProductFilter;
import group3.domain.catalog.ProductSort;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import group3.shared.text.TextUtil;
import java.util.Comparator;

/**
 * Điều kiện tra cứu catalog công khai: từ khóa, danh mục, thương hiệu, khoảng giá, kích cỡ, màu và cách sắp
 * xếp. Trường null hoặc rỗng được bỏ qua; khi không chọn cách sắp xếp, sản phẩm được xếp theo ID.
 *
 * @param keyword Từ khóa tìm trong tên, thương hiệu và tên danh mục.
 * @param categoryId ID danh mục.
 * @param brand Thương hiệu.
 * @param minPrice Giá thấp nhất.
 * @param maxPrice Giá cao nhất.
 * @param size Kích cỡ biến thể.
 * @param color Màu biến thể.
 * @param sort Cách sắp xếp.
 */
public record CatalogQuery(
    String keyword,
    String categoryId,
    String brand,
    Money minPrice,
    Money maxPrice,
    String size,
    String color,
    ProductSort sort) {

  /**
   * Chuẩn hóa chuỗi rỗng thành null và kiểm tra khoảng giá hợp lệ.
   */
  public CatalogQuery {
    keyword = blankToNull(keyword);
    categoryId = blankToNull(categoryId);
    brand = blankToNull(brand);
    size = blankToNull(size);
    color = blankToNull(color);
    if (minPrice != null && maxPrice != null && maxPrice.isLessThan(minPrice))
      throw new ValidationException("INVALID_PRICE_RANGE");
  }

  /**
   * Truy vấn không có điều kiện, xếp theo ID.
   */
  public static CatalogQuery all() {
    return new CatalogQuery(null, null, null, null, null, null, null, null);
  }

  /**
   * Truy vấn chỉ lọc theo danh mục, giữ tương thích với API phân trang cũ.
   */
  public static CatalogQuery byCategory(String categoryId) {
    return new CatalogQuery(null, categoryId, null, null, null, null, null, null);
  }

  /**
   * Kiểm tra sản phẩm khớp mọi điều kiện của truy vấn.
   */
  public boolean matches(Product product) {
    if (categoryId != null && !product.getCategory().getId().equals(categoryId)) return false;
    if (keyword != null
        && !TextUtil.containsIgnoreAccents(
            product.getName() + " " + product.getBrand() + " " + product.getCategory().getName(),
            keyword)) return false;
    ProductFilter filter =
        new ProductFilter().brand(brand).priceBetween(minPrice, maxPrice).size(size).color(color);
    return filter.matches(product);
  }

  /**
   * Trả tiêu chí sắp xếp; mặc định theo ID để phân trang ổn định.
   */
  public Comparator<Product> comparator() {
    return sort == null ? Comparator.comparing(Product::getId) : sort.getComparator();
  }

  /**
   * Tạo dấu vân tay của truy vấn cùng kích thước trang để gắn vào con trỏ.
   */
  public String fingerprint(int limit) {
    return Fingerprint.of(
        keyword,
        categoryId,
        brand,
        minPrice == null ? null : minPrice.toString(),
        maxPrice == null ? null : maxPrice.toString(),
        size,
        color,
        sort == null ? null : sort.name(),
        "" + limit);
  }

  /**
   * Trả null cho chuỗi null hoặc chỉ có khoảng trắng, ngược lại bỏ khoảng trắng hai đầu.
   */
  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}

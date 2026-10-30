package group3.domain.catalog;

import group3.shared.text.TextUtil;
import java.util.Comparator;

/**
 * Các cách sắp xếp sản phẩm kèm Comparator tương ứng; dùng ID làm tiêu chí phụ để kết quả ổn định khi giá trị
 * chính bằng nhau.
 */
public enum ProductSort {
  NEWEST("Mới nhất", Comparator.comparing(Product::getCreatedAt).reversed()),
  PRICE_ASC("Giá tăng dần", Comparator.comparing(Product::getPrice)),
  PRICE_DESC("Giá giảm dần", Comparator.comparing(Product::getPrice).reversed()),
  NAME("Tên A-Z", Comparator.comparing(product -> TextUtil.normalize(product.getName()))),
  BEST_SELLING("Bán chạy nhất", Comparator.comparingInt(Product::getSoldCount).reversed());

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;
  // Tiêu chí so sánh để sắp xếp sản phẩm.
  private final Comparator<Product> comparator;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  ProductSort(String label, Comparator<Product> comparator) {
    this.label = label;
    this.comparator = comparator;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }

  /**
   * Lấy tiêu chí sắp xếp, bổ sung ID làm tiêu chí phụ khi các giá trị chính bằng nhau.
   */
  public Comparator<Product> getComparator() {
    return comparator.thenComparing(Product::getId);
  }
}

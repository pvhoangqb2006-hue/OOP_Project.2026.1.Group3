package group3.domain.catalog;

import group3.shared.text.TextUtil;
import java.util.Comparator;

public enum ProductSort {
  NEWEST("Mới nhất", Comparator.comparing(Product::getCreatedAt).reversed()),
  PRICE_ASC("Giá tăng dần", Comparator.comparing(Product::getPrice)),
  PRICE_DESC("Giá giảm dần", Comparator.comparing(Product::getPrice).reversed()),
  NAME("Tên A-Z", Comparator.comparing(product -> TextUtil.normalize(product.getName()))),
  BEST_SELLING("Bán chạy nhất", Comparator.comparingInt(Product::getSoldCount).reversed());

  private final String label;
  private final Comparator<Product> comparator;

  ProductSort(String label, Comparator<Product> comparator) {
    this.label = label;
    this.comparator = comparator;
  }

  public String getLabel() {
    return label;
  }

  public Comparator<Product> getComparator() {
    return comparator.thenComparing(Product::getId);
  }
}

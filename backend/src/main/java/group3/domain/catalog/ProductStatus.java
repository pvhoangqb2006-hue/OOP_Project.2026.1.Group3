package group3.domain.catalog;

/**
 * Các trạng thái của sản phẩm từ chờ duyệt đến đang bán, bị từ chối hoặc đã gỡ.
 */
public enum ProductStatus {
  PENDING("Chờ duyệt"),
  ACTIVE("Đang bán"),
  REJECTED("Bị từ chối"),
  REMOVED("Đã gỡ");

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  ProductStatus(String label) {
    this.label = label;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }
}

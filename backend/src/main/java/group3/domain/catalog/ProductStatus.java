package group3.domain.catalog;

public enum ProductStatus {
  PENDING("Chờ duyệt"),
  ACTIVE("Đang bán"),
  REJECTED("Bị từ chối"),
  REMOVED("Đã gỡ");

  private final String label;

  ProductStatus(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}

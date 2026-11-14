package group3.domain.recommendation;

/**
 * Vị trí hiển thị gợi ý trên website; mỗi vị trí dùng ngữ cảnh khác nhau khi xếp hạng sản phẩm.
 */
public enum RecommendationPlacement {
  HOME("Trang chủ"),
  RELATED("Sản phẩm liên quan"),
  PERSONALIZED("Dành cho bạn"),
  CART("Gợi ý theo giỏ hàng");

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;

  /**
   * Gắn nhãn hiển thị cho giá trị enum.
   */
  RecommendationPlacement(String label) {
    this.label = label;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }
}

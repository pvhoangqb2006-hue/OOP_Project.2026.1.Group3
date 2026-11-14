package group3.domain.tracking;

/**
 * Các loại hành vi được ghi nhận. Trọng số quyết định mức ảnh hưởng tới hồ sơ hành vi; client chỉ được gửi
 * các loại hiển thị/nhấn/xem, còn yêu thích, giỏ hàng và mua hàng do backend tự ghi.
 */
public enum EventType {
  IMPRESSION("Hiển thị", 0, true),
  CLICK("Nhấn vào", 2, true),
  VIEW("Xem chi tiết", 1, true),
  FAVORITE("Yêu thích", 3, false),
  ADD_TO_CART("Thêm vào giỏ", 4, false),
  REMOVE_FROM_CART("Bỏ khỏi giỏ", 0, false),
  PURCHASE("Mua hàng", 5, false);

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;
  // Điểm cộng vào sở thích danh mục/thương hiệu.
  private final int weight;
  // Client có được gửi loại sự kiện này hay không.
  private final boolean clientAllowed;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  EventType(String label, int weight, boolean clientAllowed) {
    this.label = label;
    this.weight = weight;
    this.clientAllowed = clientAllowed;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }

  /**
   * Trả điểm cộng cho hồ sơ hành vi.
   */
  public int getWeight() {
    return weight;
  }

  /**
   * Cho biết client có được gửi trực tiếp loại sự kiện này hay không.
   */
  public boolean isClientAllowed() {
    return clientAllowed;
  }
}

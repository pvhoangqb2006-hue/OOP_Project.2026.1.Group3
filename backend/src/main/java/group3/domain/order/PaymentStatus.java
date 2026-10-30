package group3.domain.order;

/**
 * Các trạng thái thanh toán, gồm chưa trả, đang xử lý, đã trả, thất bại, đang hoàn và đã hoàn tiền.
 */
public enum PaymentStatus {
  UNPAID("Chưa thanh toán"),
  PROCESSING("Đang xử lý"),
  REFUNDING("Đang hoàn tiền"),
  PAID("Đã thanh toán"),
  FAILED("Thanh toán thất bại"),
  REFUNDED("Đã hoàn tiền");

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  PaymentStatus(String label) {
    this.label = label;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }
}

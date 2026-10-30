package group3.domain.order;

/**
 * Các phương thức thanh toán; cờ online phân biệt trả trước qua cổng thanh toán với thu tiền khi giao hàng
 * (COD).
 */
public enum PaymentMethod {
  COD("Thanh toán khi nhận hàng", false),
  CARD("Thẻ ngân hàng", true),
  E_WALLET("Ví điện tử", true);

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;
  // Có cần thu tiền trực tuyến trước khi xác nhận đơn hay không.
  private final boolean online;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  PaymentMethod(String label, boolean online) {
    this.label = label;
    this.online = online;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }

  /**
   * Phân biệt thanh toán trực tuyến với COD để chọn luồng thu tiền.
   */
  public boolean isOnline() {
    return online;
  }
}

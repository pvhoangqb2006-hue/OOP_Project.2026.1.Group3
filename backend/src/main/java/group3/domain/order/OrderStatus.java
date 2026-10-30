package group3.domain.order;

/**
 * Các trạng thái đơn hàng và quy tắc chuyển trạng thái hợp lệ; trạng thái đã hủy hoặc đã hoàn tiền kết thúc
 * vòng đời.
 */
public enum OrderStatus {
  PENDING("Chờ thanh toán"),
  CONFIRMED("Đã xác nhận"),
  SHIPPING("Đang giao"),
  DELIVERED("Đã giao"),
  CANCELLED("Đã hủy"),
  REFUNDED("Đã hoàn tiền");

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  OrderStatus(String label) {
    this.label = label;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }

  /**
   * Liệt kê các bước chuyển hợp lệ theo trạng thái hiện tại; đơn hủy/hoàn tiền không chuyển tiếp.
   */
  public boolean canChangeTo(OrderStatus next) {
    return switch (this) {
      case PENDING -> next == CONFIRMED || next == CANCELLED;
      case CONFIRMED -> next == SHIPPING || next == CANCELLED;
      case SHIPPING -> next == DELIVERED;
      case DELIVERED -> next == REFUNDED;
      case CANCELLED, REFUNDED -> false;
    };
  }
}

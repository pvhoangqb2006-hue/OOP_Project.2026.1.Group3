package group3.domain.order;

public enum OrderStatus {
  PENDING("Chờ thanh toán"),
  CONFIRMED("Đã xác nhận"),
  SHIPPING("Đang giao"),
  DELIVERED("Đã giao"),
  CANCELLED("Đã hủy"),
  REFUNDED("Đã hoàn tiền");

  private final String label;

  OrderStatus(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }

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

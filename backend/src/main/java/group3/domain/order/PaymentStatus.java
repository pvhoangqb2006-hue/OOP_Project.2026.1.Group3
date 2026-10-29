package group3.domain.order;

public enum PaymentStatus {
  UNPAID("Chưa thanh toán"),
  PROCESSING("Đang xử lý"),
  REFUNDING("Đang hoàn tiền"),
  PAID("Đã thanh toán"),
  FAILED("Thanh toán thất bại"),
  REFUNDED("Đã hoàn tiền");

  private final String label;

  PaymentStatus(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}

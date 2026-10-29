package group3.domain.order;

public enum PaymentMethod {
  COD("Thanh toán khi nhận hàng", false),
  CARD("Thẻ ngân hàng", true),
  E_WALLET("Ví điện tử", true);

  private final String label;
  private final boolean online;

  PaymentMethod(String label, boolean online) {
    this.label = label;
    this.online = online;
  }

  public String getLabel() {
    return label;
  }

  public boolean isOnline() {
    return online;
  }
}

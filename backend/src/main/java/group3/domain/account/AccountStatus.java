package group3.domain.account;

public enum AccountStatus {
  ACTIVE("Đang hoạt động"),
  LOCKED("Bị khóa"),
  DELETED("Đã xóa");

  private final String label;

  AccountStatus(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}

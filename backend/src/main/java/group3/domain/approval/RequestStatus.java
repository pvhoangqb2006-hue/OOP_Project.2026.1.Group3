package group3.domain.approval;

public enum RequestStatus {
  PENDING("Chờ duyệt"),
  APPROVED("Đã duyệt"),
  REJECTED("Từ chối");

  private final String label;

  RequestStatus(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}

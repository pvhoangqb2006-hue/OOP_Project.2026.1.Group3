package group3.domain.approval;

/**
 * Các trạng thái xử lý yêu cầu: chờ duyệt, đã duyệt hoặc bị từ chối.
 */
public enum RequestStatus {
  PENDING("Chờ duyệt"),
  APPROVED("Đã duyệt"),
  REJECTED("Từ chối");

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  RequestStatus(String label) {
    this.label = label;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }
}

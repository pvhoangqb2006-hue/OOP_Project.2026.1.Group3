package group3.domain.account;

/**
 * Các trạng thái của tài khoản: đang hoạt động, bị khóa hoặc đã xóa. Nhãn tiếng Việt phục vụ hiển thị.
 */
public enum AccountStatus {
  ACTIVE("Đang hoạt động"),
  LOCKED("Bị khóa"),
  DELETED("Đã xóa");

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  AccountStatus(String label) {
    this.label = label;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }
}

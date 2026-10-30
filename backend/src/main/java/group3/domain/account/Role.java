package group3.domain.account;

/**
 * Các vai trò khách hàng, nhân viên và quản lý dùng để phân quyền; mỗi giá trị có nhãn tiếng Việt.
 */
public enum Role {
  CUSTOMER("Khách hàng"),
  STAFF("Nhân viên"),
  MANAGER("Quản lý");

  // Nhãn dễ đọc dùng khi hiển thị.
  private final String label;

  /**
   * Gắn nhãn hiển thị và các thuộc tính tương ứng cho giá trị enum.
   */
  Role(String label) {
    this.label = label;
  }

  /**
   * Trả nhãn hiển thị.
   */
  public String getLabel() {
    return label;
  }
}

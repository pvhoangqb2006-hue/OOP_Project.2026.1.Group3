package group3.domain.account;

import group3.shared.validation.Guard;

/**
 * Tài khoản nhân viên, kế thừa thông tin của User và bổ sung chức vụ. Manager cũng là một Staff nên có thể sử
 * dụng các chức năng dành cho nhân viên.
 */
public class Staff extends User {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Chức vụ của nhân viên.
  private String position;

  /**
   * Khởi tạo phần tài khoản kế thừa và kiểm tra chức vụ không rỗng.
   */
  public Staff(String email, String password, String fullName, String phone, String position) {
    super(email, password, fullName, phone);
    this.position = Guard.notBlank(position, "Chức vụ");
  }

  /**
   * Trả vai trò nhân viên.
   */
  @Override
  public Role getRole() {
    return Role.STAFF;
  }

  /** Trả chức vụ hiện tại của nhân viên. */
  public String getPosition() {
    return position;
  }

  /**
   * Kiểm tra chức vụ không rỗng rồi cập nhật.
   */
  public void changePosition(String position) {
    this.position = Guard.notBlank(position, "Chức vụ");
  }
}

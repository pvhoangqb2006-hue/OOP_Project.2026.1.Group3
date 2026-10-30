package group3.domain.account;

/**
 * Tài khoản quản lý kế thừa Staff và ghi đè vai trò thành MANAGER; quyền duyệt và quản trị được kiểm tra tại
 * tầng dịch vụ.
 */
public class Manager extends Staff {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Chuyển thông tin tài khoản và chức vụ cho constructor của Staff.
   */
  public Manager(String email, String password, String fullName, String phone, String position) {
    super(email, password, fullName, phone, position);
  }

  /**
   * Ghi đè vai trò kế thừa để nhận diện tài khoản quản lý.
   */
  @Override
  public Role getRole() {
    return Role.MANAGER;
  }
}

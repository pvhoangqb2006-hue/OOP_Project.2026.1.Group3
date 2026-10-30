package group3.domain.account;

import group3.domain.common.BaseEntity;
import group3.shared.exception.AccessDeniedException;
import group3.shared.validation.Guard;

/**
 * Lớp trừu tượng chứa thông tin và trạng thái chung của tài khoản. Các lớp con cung cấp vai trò cụ thể qua
 * getRole(); mật khẩu được lưu dưới dạng đã băm.
 */
public abstract class User extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Email dùng để nhận diện và đăng nhập tài khoản.
  private final String email;
  // Mật khẩu đã băm; không phải mật khẩu rõ.
  private String passwordHash;
  // Họ tên người dùng.
  private String fullName;
  // Số điện thoại đã kiểm tra định dạng.
  private String phone;
  // Trạng thái hiện tại của đối tượng.
  private AccountStatus status = AccountStatus.ACTIVE;

  /**
   * Khởi tạo thông tin chung, chuẩn hóa email và kiểm tra mật khẩu đã băm, họ tên, điện thoại.
   */
  protected User(String email, String password, String fullName, String phone) {
    super();
    this.email = Guard.email(email);
    this.passwordHash = Guard.notBlank(password, "Encoded credential");
    this.fullName = Guard.notBlank(fullName, "Họ tên");
    this.phone = Guard.phone(phone);
  }

  /**
   * Để lớp con xác định vai trò tài khoản, phục vụ phân quyền.
   */
  public abstract Role getRole();

  /**
   * Trả mật khẩu đã băm.
   */
  public String getPasswordHash() {
    return passwordHash;
  }

  /**
   * Chỉ thay mật khẩu đã băm khi tài khoản đang hoạt động; không nhận chuỗi rỗng.
   */
  public void changeCredential(String encoded) {
    ensureActive();
    passwordHash = Guard.notBlank(encoded, "Encoded credential");
  }

  /**
   * Đánh dấu tài khoản đã xóa, giữ lại thực thể để bảo toàn các tham chiếu lịch sử.
   */
  public void delete() {
    status = AccountStatus.DELETED;
  }

  /**
   * Kiểm tra cả họ tên và số điện thoại trước khi cập nhật để tránh sửa dở dang.
   */
  public void updateProfile(String fullName, String phone) {
    String newName = Guard.notBlank(fullName, "Họ tên");
    String newPhone = Guard.phone(phone);
    this.fullName = newName;
    this.phone = newPhone;
  }

  /**
   * Khóa tài khoản nếu tài khoản chưa bị xóa.
   */
  public void lock() {
    ensureNotDeleted();
    status = AccountStatus.LOCKED;
  }

  /**
   * Kích hoạt lại tài khoản bị khóa; không khôi phục tài khoản đã xóa.
   */
  public void unlock() {
    ensureNotDeleted();
    status = AccountStatus.ACTIVE;
  }

  /**
   * Kiểm tra tài khoản có ở trạng thái ACTIVE hay không.
   */
  public boolean isActive() {
    return status == AccountStatus.ACTIVE;
  }

  /**
   * Chặn thao tác với tài khoản đã xóa bằng ngoại lệ truy cập.
   */
  private void ensureNotDeleted() {
    if (status == AccountStatus.DELETED) throw new AccessDeniedException("Account was deleted");
  }

  /**
   * Ném lỗi truy cập nếu tài khoản không ở trạng thái hoạt động.
   */
  public void ensureActive() {
    if (!isActive()) {
      throw new AccessDeniedException("Tài khoản " + email + " đang bị khóa");
    }
  }

  /**
   * Trả email.
   */
  public String getEmail() {
    return email;
  }

  /**
   * Trả họ tên.
   */
  public String getFullName() {
    return fullName;
  }

  /**
   * Trả số điện thoại.
   */
  public String getPhone() {
    return phone;
  }

  /**
   * Trả trạng thái hiện tại.
   */
  public AccountStatus getStatus() {
    return status;
  }

  /**
   * Trả chuỗi mô tả đối tượng để hiển thị.
   */
  @Override
  public String toString() {
    return fullName + " (" + email + ")";
  }
}

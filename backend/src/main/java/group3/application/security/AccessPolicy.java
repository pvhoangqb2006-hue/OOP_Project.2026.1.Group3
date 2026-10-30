package group3.application.security;

import group3.application.port.persistence.Repository;
import group3.application.port.security.CurrentIdentity;
import group3.domain.account.Customer;
import group3.domain.account.Manager;
import group3.domain.account.Staff;
import group3.domain.account.User;
import group3.shared.exception.AccessDeniedException;

/**
 * Kiểm tra danh tính đã xác thực và trạng thái tài khoản trước khi cấp quyền theo kiểu User, Customer, Staff
 * hoặc Manager.
 */
public final class AccessPolicy {
  // Nguồn ID đáng tin cậy của người đã xác thực.
  private final CurrentIdentity identity;
  // Repository lưu tài khoản.
  private final Repository<User> users;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public AccessPolicy(CurrentIdentity identity, Repository<User> users) {
    this.identity = identity;
    this.users = users;
  }

  /**
   * Đọc ID từ nguồn xác thực, tìm tài khoản và kiểm tra tài khoản còn hoạt động.
   */
  public User user() {
    String id = identity.userId();
    if (id == null) throw new AccessDeniedException("AUTHENTICATION_REQUIRED");
    User user =
        users.findById(id).orElseThrow(() -> new AccessDeniedException("AUTHENTICATION_REQUIRED"));
    user.ensureActive();
    return user;
  }

  /**
   * Yêu cầu tài khoản hiện tại là khách hàng.
   */
  public Customer customer() {
    return require(Customer.class);
  }

  /**
   * Yêu cầu tài khoản thuộc Staff; Manager kế thừa Staff nên cũng hợp lệ.
   */
  public Staff staff() {
    return require(Staff.class);
  }

  /**
   * Yêu cầu tài khoản hiện tại là quản lý.
   */
  public Manager manager() {
    return require(Manager.class);
  }

  /**
   * Kiểm tra kiểu tài khoản sau xác thực; ném lỗi FORBIDDEN nếu không đúng quyền.
   */
  private <T extends User> T require(Class<T> type) {
    User user = user();
    if (!type.isInstance(user)) throw new AccessDeniedException("FORBIDDEN");
    return type.cast(user);
  }
}

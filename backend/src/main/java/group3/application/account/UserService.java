package group3.application.account;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.security.CredentialHasher;
import group3.application.security.AccessPolicy;
import group3.domain.account.AccountStatus;
import group3.domain.account.Customer;
import group3.domain.account.Manager;
import group3.domain.account.Role;
import group3.domain.account.Staff;
import group3.domain.account.User;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.text.TextUtil;
import group3.shared.validation.Guard;
import java.util.List;

/**
 * Dịch vụ tra cứu tài khoản và quản trị nhân viên. Các thao tác thay đổi tài khoản yêu cầu quản lý và ngăn
 * quản lý sửa trạng thái của chính mình.
 */
public final class UserService {
  // Repository lưu tài khoản.
  private final Repository<User> users;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;
  // Bộ băm và đối chiếu mật khẩu.
  private final CredentialHasher passwords;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public UserService(
      Repository<User> users, UnitOfWork tx, AccessPolicy access, CredentialHasher passwords) {
    this.users = users;
    this.tx = tx;
    this.access = access;
    this.passwords = passwords;
  }

  /**
   * Cho nhân viên tìm tài khoản theo tên, email hoặc điện thoại, không phân biệt dấu.
   */
  public List<User> searchUsers(String keyword) {
    return tx.read(
        () -> {
          access.staff();
          String text = Guard.notBlank(keyword, "Keyword");
          return users.findAll().stream()
              .filter(
                  u ->
                      TextUtil.containsIgnoreAccents(
                          u.getFullName() + " " + u.getEmail() + " " + u.getPhone(), text))
              .toList();
        });
  }

  /**
   * Cho nhân viên lọc tài khoản theo vai trò và trạng thái; null bỏ qua tiêu chí.
   */
  public List<User> filterUsers(Role role, AccountStatus status) {
    return tx.read(
        () -> {
          access.staff();
          return users.findAll().stream()
              .filter(u -> role == null || u.getRole() == role)
              .filter(u -> status == null || u.getStatus() == status)
              .toList();
        });
  }

  /**
   * Cho nhân viên tìm và lọc tài khoản cùng lúc; từ khóa rỗng hoặc tiêu chí null được bỏ qua.
   */
  public List<User> findUsers(String keyword, Role role, AccountStatus status) {
    return tx.read(
        () -> {
          access.staff();
          String text = keyword == null || keyword.isBlank() ? null : keyword.trim();
          return users.findAll().stream()
              .filter(
                  u ->
                      text == null
                          || TextUtil.containsIgnoreAccents(
                              u.getFullName() + " " + u.getEmail() + " " + u.getPhone(), text))
              .filter(u -> role == null || u.getRole() == role)
              .filter(u -> status == null || u.getStatus() == status)
              .toList();
        });
  }

  /**
   * Cho quản lý khóa tài khoản khác trong giao dịch.
   */
  public void lockUser(String id) {
    tx.run(
        () -> {
          User user = other(id);
          user.lock();
          users.save(user);
        });
  }

  /**
   * Cho quản lý mở khóa tài khoản khác nếu chưa bị xóa.
   */
  public void unlockUser(String id) {
    tx.run(
        () -> {
          User user = other(id);
          user.unlock();
          users.save(user);
        });
  }

  /**
   * Cho quản lý đánh dấu xóa khách hàng; tài khoản nhân viên phải dùng luồng quản lý nhân sự.
   */
  public void deleteUser(String id) {
    tx.run(
        () -> {
          User user = other(id);
          if (!(user instanceof Customer)) throw new BusinessRuleException("USE_STAFF_MANAGEMENT");
          user.delete();
          users.save(user);
        });
  }

  /**
   * Cho quản lý xem các tài khoản thuộc kiểu Staff, bao gồm Manager.
   */
  public List<Staff> viewStaff() {
    return tx.read(
        () -> {
          access.manager();
          return users.findAll().stream()
              .filter(Staff.class::isInstance)
              .map(Staff.class::cast)
              .toList();
        });
  }

  /**
   * Cho quản lý tạo nhân viên với email duy nhất và mật khẩu đã băm.
   */
  public Staff addStaff(String email, String password, String name, String phone, String position) {
    return tx.write(
        () -> {
          access.manager();
          String normalized = Guard.email(email);
          if (users.findAll().stream().anyMatch(u -> u.getEmail().equals(normalized)))
            throw new ConflictException("EMAIL_EXISTS");
          Staff staff =
              new Staff(
                  normalized, passwords.encode(Guard.password(password)), name, phone, position);
          users.insert(staff);
          return staff;
        });
  }

  /**
   * Cho quản lý sửa hồ sơ và chức vụ của nhân viên đang hoạt động.
   */
  public void updateStaff(String id, String name, String phone, String position) {
    tx.run(
        () -> {
          access.manager();
          String validPosition = Guard.notBlank(position, "Position");
          User target = users.getById(id);
          if (!(target instanceof Staff staff)) throw new NotFoundException("RESOURCE_NOT_FOUND");
          staff.ensureActive();
          staff.updateProfile(name, phone);
          staff.changePosition(validPosition);
          users.save(staff);
        });
  }

  /**
   * Cho quản lý đánh dấu xóa một tài khoản nhân viên khác.
   */
  public void removeStaff(String id) {
    tx.run(
        () -> {
          User user = other(id);
          if (!(user instanceof Staff)) throw new NotFoundException("RESOURCE_NOT_FOUND");
          user.delete();
          users.save(user);
        });
  }

  /**
   * Lấy tài khoản đích sau khi kiểm tra quyền quản lý và chặn tự thay đổi trạng thái.
   */
  private User other(String id) {
    Manager actor = access.manager();
    User target = users.getById(id);
    if (actor.equals(target)) throw new BusinessRuleException("CANNOT_MODIFY_SELF");
    return target;
  }
}

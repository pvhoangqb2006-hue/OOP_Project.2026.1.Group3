package group3.application.account;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.security.CredentialHasher;
import group3.application.security.AccessPolicy;
import group3.domain.account.Customer;
import group3.domain.account.User;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.validation.Guard;

/**
 * Dịch vụ đăng ký và quản lý hồ sơ của người dùng hiện tại; kết hợp kiểm tra dữ liệu, băm mật khẩu và giao
 * dịch lưu trữ.
 */
public final class AccountService {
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
  public AccountService(
      Repository<User> users, UnitOfWork tx, AccessPolicy access, CredentialHasher passwords) {
    this.users = users;
    this.tx = tx;
    this.access = access;
    this.passwords = passwords;
  }

  /**
   * Chuẩn hóa email, băm mật khẩu và tạo khách hàng trong giao dịch nếu email chưa tồn tại.
   */
  public Customer register(String email, String password, String fullName, String phone) {
    String normalized = Guard.email(email);
    // Băm trước khi vào giao dịch để phần tính toán mật khẩu không kéo dài thời gian giữ khóa.
    String encoded = passwords.encode(Guard.password(password));
    return tx.write(
        () -> {
          if (users.findAll().stream().anyMatch(user -> user.getEmail().equals(normalized)))
            throw new ConflictException("EMAIL_EXISTS");
          Customer customer = new Customer(normalized, encoded, fullName, phone);
          users.insert(customer);
          return customer;
        });
  }

  /**
   * Đọc hồ sơ của tài khoản đang xác thực và hoạt động.
   */
  public User viewProfile() {
    return tx.catalogRead(() -> tx.snapshot(access.user()));
  }

  /**
   * Cập nhật họ tên/điện thoại của tài khoản hiện tại và lưu trong giao dịch.
   */
  public User editProfile(String name, String phone) {
    return tx.write(
        () -> {
          User user = access.user();
          user.updateProfile(name, phone);
          users.save(user);
          return user;
        });
  }

  /**
   * Đối chiếu mật khẩu cũ, kiểm tra mật khẩu mới rồi lưu giá trị băm mới.
   */
  public void changePassword(String oldPassword, String newPassword) {
    tx.run(
        () -> {
          User user = access.user();
          if (!passwords.matches(oldPassword, user.getPasswordHash()))
            throw new AccessDeniedException("INVALID_CREDENTIALS");
          user.changeCredential(passwords.encode(Guard.password(newPassword)));
          users.save(user);
        });
  }
}

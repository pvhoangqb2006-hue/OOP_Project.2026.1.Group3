package group3.domain.account;

import group3.domain.common.BaseEntity;
import group3.shared.exception.AccessDeniedException;
import group3.shared.validation.Guard;

public abstract class User extends BaseEntity {

  private final String email;
  private String passwordHash;
  private String fullName;
  private String phone;
  private AccountStatus status = AccountStatus.ACTIVE;

  protected User(String email, String password, String fullName, String phone) {
    super();
    this.email = Guard.email(email);
    this.passwordHash = Guard.notBlank(password, "Encoded credential");
    this.fullName = Guard.notBlank(fullName, "Họ tên");
    this.phone = Guard.phone(phone);
  }

  public abstract Role getRole();

  public String getPasswordHash() {
    return passwordHash;
  }

  public void changeCredential(String encoded) {
    ensureActive();
    passwordHash = Guard.notBlank(encoded, "Encoded credential");
  }

  public void delete() {
    status = AccountStatus.DELETED;
  }

  public void updateProfile(String fullName, String phone) {
    String newName = Guard.notBlank(fullName, "Họ tên");
    String newPhone = Guard.phone(phone);
    this.fullName = newName;
    this.phone = newPhone;
  }

  public void lock() {
    ensureNotDeleted();
    status = AccountStatus.LOCKED;
  }

  public void unlock() {
    ensureNotDeleted();
    status = AccountStatus.ACTIVE;
  }

  public boolean isActive() {
    return status == AccountStatus.ACTIVE;
  }

  private void ensureNotDeleted() {
    if (status == AccountStatus.DELETED) throw new AccessDeniedException("Account was deleted");
  }

  public void ensureActive() {
    if (!isActive()) {
      throw new AccessDeniedException("Tài khoản " + email + " đang bị khóa");
    }
  }

  public String getEmail() {
    return email;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPhone() {
    return phone;
  }

  public AccountStatus getStatus() {
    return status;
  }

  @Override
  public String toString() {
    return fullName + " (" + email + ")";
  }
}

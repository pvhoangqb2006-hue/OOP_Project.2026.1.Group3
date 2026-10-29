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

public final class AccountService {
  private final Repository<User> users;
  private final UnitOfWork tx;
  private final AccessPolicy access;
  private final CredentialHasher passwords;

  public AccountService(
      Repository<User> users, UnitOfWork tx, AccessPolicy access, CredentialHasher passwords) {
    this.users = users;
    this.tx = tx;
    this.access = access;
    this.passwords = passwords;
  }

  public Customer register(String email, String password, String fullName, String phone) {
    String normalized = Guard.email(email);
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

  public User viewProfile() {
    return tx.read(access::user);
  }

  public User editProfile(String name, String phone) {
    return tx.write(
        () -> {
          User user = access.user();
          user.updateProfile(name, phone);
          users.save(user);
          return user;
        });
  }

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

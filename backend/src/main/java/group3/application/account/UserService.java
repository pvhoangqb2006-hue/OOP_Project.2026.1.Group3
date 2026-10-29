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
import java.util.*;

public final class UserService {
  private final Repository<User> users;
  private final UnitOfWork tx;
  private final AccessPolicy access;
  private final CredentialHasher passwords;

  public UserService(
      Repository<User> users, UnitOfWork tx, AccessPolicy access, CredentialHasher passwords) {
    this.users = users;
    this.tx = tx;
    this.access = access;
    this.passwords = passwords;
  }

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

  public void lockUser(String id) {
    tx.run(
        () -> {
          User user = other(id);
          user.lock();
          users.save(user);
        });
  }

  public void unlockUser(String id) {
    tx.run(
        () -> {
          User user = other(id);
          user.unlock();
          users.save(user);
        });
  }

  public void deleteUser(String id) {
    tx.run(
        () -> {
          User user = other(id);
          if (!(user instanceof Customer)) throw new BusinessRuleException("USE_STAFF_MANAGEMENT");
          user.delete();
          users.save(user);
        });
  }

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

  public void removeStaff(String id) {
    tx.run(
        () -> {
          User user = other(id);
          if (!(user instanceof Staff)) throw new NotFoundException("RESOURCE_NOT_FOUND");
          user.delete();
          users.save(user);
        });
  }

  private User other(String id) {
    Manager actor = access.manager();
    User target = users.getById(id);
    if (actor.equals(target)) throw new BusinessRuleException("CANNOT_MODIFY_SELF");
    return target;
  }
}

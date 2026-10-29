package group3.application.security;

import group3.application.port.persistence.Repository;
import group3.application.port.security.CurrentIdentity;
import group3.domain.account.Customer;
import group3.domain.account.Manager;
import group3.domain.account.Staff;
import group3.domain.account.User;
import group3.shared.exception.AccessDeniedException;

public final class AccessPolicy {
  private final CurrentIdentity identity;
  private final Repository<User> users;

  public AccessPolicy(CurrentIdentity identity, Repository<User> users) {
    this.identity = identity;
    this.users = users;
  }

  public User user() {
    String id = identity.userId();
    if (id == null) throw new AccessDeniedException("AUTHENTICATION_REQUIRED");
    User user =
        users.findById(id).orElseThrow(() -> new AccessDeniedException("AUTHENTICATION_REQUIRED"));
    user.ensureActive();
    return user;
  }

  public Customer customer() {
    return require(Customer.class);
  }

  public Staff staff() {
    return require(Staff.class);
  }

  public Manager manager() {
    return require(Manager.class);
  }

  private <T extends User> T require(Class<T> type) {
    User user = user();
    if (!type.isInstance(user)) throw new AccessDeniedException("FORBIDDEN");
    return type.cast(user);
  }
}

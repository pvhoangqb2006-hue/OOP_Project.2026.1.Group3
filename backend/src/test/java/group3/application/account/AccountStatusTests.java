package group3.application.account;

import group3.support.fixture.BackendFixture;
import group3.domain.account.AccountStatus;
import group3.domain.account.User;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng AccountStatus; mỗi test có bộ dữ liệu độc lập. */
class AccountStatusTests {
  @Test
  void deletedAccountCannotBeRecreatedByOldSessionOrRepositoryUpdate() {
    var f = new BackendFixture();
    User stale = f.tx.read(() -> f.users.getById(f.customer));
    f.identity.set(f.manager);
    f.userService.deleteUser(f.customer);
    f.identity.set(f.customer);
    assertThrows(AccessDeniedException.class, () -> f.carts.viewCart());
    assertThrows(AccessDeniedException.class, () -> f.accounts.viewProfile());
    assertEquals(AccountStatus.DELETED, f.tx.read(() -> f.users.getById(f.customer).getStatus()));
    f.tx.run(() -> f.users.delete(stale));
    assertThrows(NotFoundException.class, () -> f.tx.run(() -> f.users.save(stale)));
  }
}

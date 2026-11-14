package group3.application.account;

import group3.support.fixture.BackendFixture;
import group3.domain.account.AccountStatus;
import group3.domain.account.Role;
import group3.domain.account.User;
import group3.shared.exception.AccessDeniedException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Tìm và lọc tài khoản trong cùng một truy vấn cho màn hình quản trị. */
class UserSearchTests {
  @Test
  void staffCombinesKeywordRoleAndStatusFilters() {
    var f = new BackendFixture();
    f.accounts.register("lan@example.test", "password", "Nguyễn Thị Lan", "0901000009");
    assertThrows(AccessDeniedException.class, () -> f.userService.findUsers(null, null, null));
    f.identity.set(f.manager);
    f.userService.lockUser(f.customer);
    f.identity.set(f.staff);
    assertEquals(4, f.userService.findUsers(" ", null, null).size());
    assertEquals(2, f.userService.findUsers(null, Role.CUSTOMER, null).size());
    assertEquals(
        "lan@example.test",
        f.userService.findUsers("nguyen thi", null, null).getFirst().getEmail());
    assertEquals(
        f.customer,
        f.userService.findUsers(null, Role.CUSTOMER, AccountStatus.LOCKED).getFirst().getId());
    assertTrue(f.userService.findUsers("lan", Role.STAFF, null).isEmpty());
    assertEquals(
        java.util.List.of(f.staff),
        f.userService.findUsers("0901000002", null, AccountStatus.ACTIVE).stream()
            .map(User::getId)
            .toList());
  }
}

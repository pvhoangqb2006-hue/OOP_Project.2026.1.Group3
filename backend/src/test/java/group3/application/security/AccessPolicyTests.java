package group3.application.security;

import group3.support.fixture.BackendFixture;
import group3.shared.exception.AccessDeniedException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng AccessPolicy; mỗi test có bộ dữ liệu độc lập. */
class AccessPolicyTests {
  @Test
  void noIdentityAndUnregisteredIdentityCannotUsePrivilegedServices() {
    var f = new BackendFixture();
    f.identity.remove();
    assertThrows(AccessDeniedException.class, () -> f.carts.viewCart());
    f.identity.set(UUID.randomUUID().toString());
    assertThrows(
        AccessDeniedException.class,
        () -> f.userService.addStaff("new@example.test", "password", "New", "0901000004", "Staff"));
    f.identity.set(f.customer);
    assertThrows(AccessDeniedException.class, () -> f.approvals.pending());
  }
}

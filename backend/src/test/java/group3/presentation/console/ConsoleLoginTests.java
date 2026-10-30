package group3.presentation.console;

import group3.domain.account.Role;
import group3.shared.exception.AccessDeniedException;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Vai trò được kiểm tra cùng mật khẩu, không cấp quyền chỉ vì chọn menu quản lý. */
class ConsoleLoginTests {
  @Test
  void roleSelectionAndPasswordMustBothMatchAndLogoutRevokesAccess() {
    var backend = new ConsoleBackend(Clock.systemUTC());
    assertThrows(AccessDeniedException.class,
        () -> backend.login(Role.MANAGER, "customer@demo.local", "Demo123!"));
    assertThrows(AccessDeniedException.class, () -> backend.approvals.pending());
    assertThrows(AccessDeniedException.class,
        () -> backend.login(Role.MANAGER, "manager@demo.local", "wrong"));
    assertEquals(Role.STAFF, backend.login(Role.STAFF, "staff@demo.local", "Demo123!").getRole());
    assertThrows(AccessDeniedException.class, () -> backend.approvals.pending());
    backend.logout();
    assertThrows(AccessDeniedException.class, () -> backend.accounts.viewProfile());
    assertEquals(Role.MANAGER, backend.login(Role.MANAGER, "manager@demo.local", "Demo123!").getRole());
    assertTrue(backend.approvals.pending().isEmpty());
  }
}

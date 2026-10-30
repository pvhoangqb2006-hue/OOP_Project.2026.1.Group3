package group3.application.account;

import group3.support.fixture.BackendFixture;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Hồ sơ cá nhân và thay mật khẩu của chính người đăng nhập. */
class ProfileTests {
  @Test
  void editProfileChangesOnlyCurrentUser() {
    var f = new BackendFixture();
    f.accounts.editProfile("Tên mới", "0912345678");
    assertEquals("Tên mới", f.accounts.viewProfile().getFullName());
    assertEquals("Staff", f.tx.read(() -> f.users.getById(f.staff).getFullName()));
    assertThrows(ValidationException.class, () -> f.accounts.editProfile("Tên lỗi", "bad"));
    assertEquals("Tên mới", f.accounts.viewProfile().getFullName());
  }

  @Test
  void changePasswordChecksOldPasswordBeforeReplacingHash() {
    var f = new BackendFixture();
    assertThrows(AccessDeniedException.class, () -> f.accounts.changePassword("wrong", "newpass12"));
    f.accounts.changePassword("password", "newpass12");
    assertTrue(f.passwords.matches("newpass12", f.accounts.viewProfile().getPasswordHash()));
    assertFalse(f.passwords.matches("password", f.accounts.viewProfile().getPasswordHash()));
  }
}

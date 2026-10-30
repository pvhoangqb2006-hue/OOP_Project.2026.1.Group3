package group3.application.account;

import group3.support.fixture.BackendFixture;
import group3.domain.account.Role;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Đăng ký: chuẩn hóa email, băm mật khẩu, ngăn trùng và từ chối dữ liệu sai. */
class AccountRegistrationTests {
  @Test
  void registrationNormalizesEmailAndCreatesAnIndependentCustomerCart() {
    var f = new BackendFixture();
    var customer = f.accounts.register(" NEW@EXAMPLE.TEST ", "secret12", "Nguyễn An", "0912345678");
    assertEquals("new@example.test", customer.getEmail());
    assertEquals(Role.CUSTOMER, customer.getRole());
    assertTrue(f.passwords.matches("secret12", customer.getPasswordHash()));
    assertNotEquals("secret12", customer.getPasswordHash());
    assertTrue(customer.getCart().isEmpty());
    assertNotEquals(f.carts.viewCart().getId(), customer.getCart().getId());
  }

  @Test
  void duplicateEmailIsRejectedIgnoringCaseAndWhitespace() {
    var f = new BackendFixture();
    assertThrows(ConflictException.class,
        () -> f.accounts.register(" BUYER@EXAMPLE.TEST ", "secret12", "An", "0912345678"));
    assertEquals(3, f.tx.read(() -> f.users.findAll().size()));
  }

  @Test
  void invalidEmailPasswordAndPhoneDoNotInsertAnAccount() {
    var f = new BackendFixture();
    assertThrows(ValidationException.class, () -> f.accounts.register("bad", "secret12", "An", "0912345678"));
    assertThrows(ValidationException.class, () -> f.accounts.register("new@example.test", "short", "An", "0912345678"));
    assertThrows(ValidationException.class, () -> f.accounts.register("new@example.test", "secret12", "An", "123"));
    assertEquals(3, f.tx.read(() -> f.users.findAll().size()));
  }
}

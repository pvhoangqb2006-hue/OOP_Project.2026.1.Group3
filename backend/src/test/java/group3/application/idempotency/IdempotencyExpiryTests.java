package group3.application.idempotency;

import group3.support.fixture.BackendFixture;
import group3.application.idempotency.IdempotencyService;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Khóa chống trùng bị ràng buộc nội dung và hết hạn sau 24 giờ. */
class IdempotencyExpiryTests {
  @Test
  void expiredReceiptCannotRunActionAgain() {
    var f = new BackendFixture();
    String first = f.tx.write(() -> f.idempotency.execute(f.customer, "test", "key", "payload", () -> "original"));
    assertEquals("original", first);
    var later = new IdempotencyService(f.receipts, f.tx,
        Clock.offset(f.clock, Duration.ofHours(24)));
    var error = assertThrows(ConflictException.class,
        () -> f.tx.write(() -> later.execute(f.customer, "test", "key", "payload", () -> fail("Must not rerun"))));
    assertEquals("IDEMPOTENCY_EXPIRED", error.getMessage());
  }

  @Test
  void emptyAndOverlongKeysAreRejectedBeforeAction() {
    var f = new BackendFixture();
    assertThrows(ValidationException.class,
        () -> f.tx.write(() -> f.idempotency.execute(f.customer, "test", "", "payload", () -> "never")));
    assertThrows(ValidationException.class,
        () -> f.tx.write(() -> f.idempotency.execute(f.customer, "test", "x".repeat(129), "payload", () -> "never")));
    assertTrue(f.tx.read(() -> f.receipts.findAll().isEmpty()));
  }
}

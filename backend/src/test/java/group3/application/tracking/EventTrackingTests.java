package group3.application.tracking;

import group3.support.fixture.BackendFixture;
import group3.application.tracking.TrackingService.EventCommand;
import group3.application.tracking.TrackingService.Status;
import group3.domain.order.PaymentMethod;
import group3.domain.recommendation.RecommendationPlacement;
import group3.domain.tracking.EventType;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Ghi sự kiện hành vi: chống trùng, kiểm tra dữ liệu, cập nhật hồ sơ và sự kiện mua từ backend. */
class EventTrackingTests {
  private static EventCommand view(String id, String product, Instant at) {
    return new EventCommand(id, "view", product, null, at, 1500L);
  }

  @Test
  void duplicateEventIsAcceptedOnceAndConflictingReuseIsRejected() {
    var f = new BackendFixture();
    Instant now = f.clock.instant();
    String id = UUID.randomUUID().toString();
    assertEquals(Status.ACCEPTED, f.tracking.record(view(id, f.product, now)).status());
    assertEquals(Status.DUPLICATE, f.tracking.record(view(id.toUpperCase(), f.product, now)).status());
    var changed = new EventCommand(id, "CLICK", f.product, null, now, null);
    assertThrows(ConflictException.class, () -> f.tracking.record(changed));
    assertEquals(1, f.tx.read(() -> f.events.findAll().size()));
    var behavior = f.tx.read(() -> f.behaviors.getById("user:" + f.customer));
    assertEquals(List.of(f.product), behavior.getRecentProducts());
    assertEquals(List.of(f.category), behavior.topCategories(3));
  }

  @Test
  void invalidEventsAreRejectedWithSpecificCodes() {
    var f = new BackendFixture();
    Instant now = f.clock.instant();
    String id = UUID.randomUUID().toString();
    assertCode(f, "INVALID_EVENT_ID", new EventCommand("abc", "VIEW", f.product, null, now, null));
    assertCode(f, "INVALID_EVENT_TYPE", new EventCommand(id, "SCROLL", f.product, null, now, null));
    assertCode(f, "EVENT_TYPE_NOT_ALLOWED", new EventCommand(id, "PURCHASE", f.product, null, now, null));
    assertCode(f, "UNKNOWN_PRODUCT", new EventCommand(id, "VIEW", "missing", null, now, null));
    assertCode(f, "INVALID_TIMESTAMP", new EventCommand(id, "VIEW", f.product, null, now.plus(Duration.ofHours(1)), null));
    assertCode(f, "INVALID_TIMESTAMP", new EventCommand(id, "VIEW", f.product, null, now.minus(Duration.ofDays(8)), null));
    assertCode(f, "INVALID_DWELL_TIME", new EventCommand(id, "CLICK", f.product, null, now, 10L));
    assertCode(f, "INVALID_DWELL_TIME", new EventCommand(id, "VIEW", f.product, null, now, -1L));
    assertCode(f, "UNKNOWN_RECOMMENDATION", new EventCommand(id, "CLICK", f.product, UUID.randomUUID().toString(), now, null));
    f.identity.remove();
    assertThrows(AccessDeniedException.class, () -> f.tracking.record(view(id, f.product, now)));
  }

  @Test
  void batchProcessesEachEventIndependently() {
    var f = new BackendFixture();
    Instant now = f.clock.instant();
    String id = UUID.randomUUID().toString();
    var results =
        f.tracking.recordBatch(
            java.util.Arrays.asList(
                view(id, f.product, now),
                view(id, f.product, now),
                new EventCommand(UUID.randomUUID().toString(), "IMPRESSION", f.product, null, now, null),
                new EventCommand(UUID.randomUUID().toString(), "VIEW", "missing", null, now, null),
                null));
    assertEquals(
        List.of(Status.ACCEPTED, Status.DUPLICATE, Status.ACCEPTED, Status.REJECTED, Status.REJECTED),
        results.stream().map(TrackingService.EventResult::status).toList());
    assertThrows(ValidationException.class, () -> f.tracking.recordBatch(List.of()));
    assertEquals(2, f.tx.read(() -> f.events.findAll().size()));
  }

  @Test
  void recommendationClicksMustReferenceReturnedProducts() {
    var f = new BackendFixture();
    String other = f.addProduct("Other", "Brand A");
    var shown = f.recommendations().recommend(RecommendationPlacement.HOME, null, 1);
    String returned = shown.items().getFirst().product().getId();
    String notReturned = returned.equals(other) ? f.product : other;
    Instant now = f.clock.instant();
    var click = new EventCommand(UUID.randomUUID().toString(), "CLICK", returned, shown.requestId(), now, null);
    assertEquals(Status.ACCEPTED, f.tracking.record(click).status());
    var wrong = new EventCommand(UUID.randomUUID().toString(), "CLICK", notReturned, shown.requestId(), now, null);
    assertCode(f, "UNKNOWN_RECOMMENDATION", wrong);
  }

  @Test
  void backendRecordsCartAndPurchaseEventsOnce() {
    var f = new BackendFixture();
    f.cart(2);
    var order = f.place(PaymentMethod.COD);
    f.tracking.recordPurchase(order);
    var types = f.tx.read(() -> f.events.findAll().stream().map(e -> e.getType()).toList());
    assertEquals(List.of(EventType.ADD_TO_CART, EventType.PURCHASE), types);
    assertTrue(f.tx.read(() -> f.events.findAll().stream().allMatch(e -> e.isFromBackend())));
    var behavior = f.tx.read(() -> f.behaviors.getById("user:" + f.customer));
    assertEquals(2, behavior.getEventCount());
  }

  @Test
  void aDifferentShopperCannotAttributeClicksToPrivateRecommendations() {
    var f = new BackendFixture();
    var privateResult = f.recommendations().recommend(RecommendationPlacement.PERSONALIZED, null, 1);
    f.identity.remove();
    f.profile.set(f.profileService.startProfile().profileId());
    var click = new EventCommand(UUID.randomUUID().toString(), "CLICK", f.product,
        privateResult.requestId(), f.clock.instant(), null);
    assertCode(f, "UNKNOWN_RECOMMENDATION", click);
    var anonymousResult = f.recommendations().recommend(RecommendationPlacement.PERSONALIZED, null, 1);
    f.identity.set(f.customer);
    assertEquals(Status.ACCEPTED, f.tracking.record(click).status());
    var beforeLogin = new EventCommand(UUID.randomUUID().toString(), "CLICK", f.product,
        anonymousResult.requestId(), f.clock.instant(), null);
    assertCode(f, "UNKNOWN_RECOMMENDATION", beforeLogin);
    f.profileService.mergeIntoCurrentUser(f.profile.get());
    assertEquals(Status.ACCEPTED, f.tracking.record(beforeLogin).status());
  }

  @Test
  void replayUsesStoredFingerprintAfterTheEventTimestampBecomesTooOld() {
    var f = new BackendFixture();
    var click = new EventCommand(UUID.randomUUID().toString(), "CLICK", f.product,
        null, f.clock.instant(), null);
    assertEquals(Status.ACCEPTED, f.tracking.record(click).status());
    f.clock.advance(Duration.ofDays(8));
    assertEquals(Status.DUPLICATE, f.tracking.record(click).status());
    assertEquals(1, f.tx.read(() -> f.events.findAll().size()));
  }

  private static void assertCode(BackendFixture f, String code, EventCommand command) {
    var error = assertThrows(ValidationException.class, () -> f.tracking.record(command));
    assertEquals(code, error.getMessage());
  }
}

package group3.frontend.tracking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import group3.frontend.api.dto.EngagementDtos.TrackEventRequest;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class EventTrackerTest {
  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-12-06T10:30:00Z"), ZoneOffset.UTC);

  @Test
  void deduplicatesImpressionsChunksBatchesAndAttachesRecommendationRequestId() {
    List<List<TrackEventRequest>> batches = new ArrayList<>();
    EventTracker tracker =
        new EventTracker(
            new EventTracker.EventSink() {
              @Override
              public void sendSingle(TrackEventRequest event) {}

              @Override
              public void sendBatch(List<TrackEventRequest> events) {
                batches.add(events);
              }
            },
            Runnable::run,
            FIXED_CLOCK);

    List<String> manyIds = IntStream.rangeClosed(1, 105).mapToObj(i -> "art-" + i).toList();
    tracker.trackImpressions("rec:HOME", manyIds, "req-home-1");
    // Re-emitting the exact same surface + requestId should be completely deduplicated.
    tracker.trackImpressions("rec:HOME", manyIds, "req-home-1");

    assertEquals(2, batches.size());
    assertEquals(100, batches.get(0).size());
    assertEquals(5, batches.get(1).size());

    TrackEventRequest first = batches.get(0).getFirst();
    assertNotNull(UUID.fromString(first.eventId()));
    assertEquals("IMPRESSION", first.type());
    assertEquals("art-1", first.articleId());
    assertEquals("req-home-1", first.recommendationRequestId());
    assertEquals("2026-12-06T10:30:00Z", first.occurredAt());
    assertNull(first.dwellMs());

    // After reset(), impressions can be sent again.
    tracker.reset();
    tracker.trackImpressions("rec:HOME", List.of("art-1"), "req-home-1");
    assertEquals(3, batches.size());
    assertEquals(1, batches.get(2).size());
  }

  @Test
  void sendsClickWithoutDwellAndClampsViewDwellTime() {
    List<TrackEventRequest> singles = new ArrayList<>();
    EventTracker tracker =
        new EventTracker(
            new EventTracker.EventSink() {
              @Override
              public void sendSingle(TrackEventRequest event) {
                singles.add(event);
              }

              @Override
              public void sendBatch(List<TrackEventRequest> events) {}
            },
            Runnable::run,
            FIXED_CLOCK);

    tracker.trackClick("art-7", "req-rel-2");
    tracker.trackView("art-7", "req-rel-2", -500L);
    tracker.trackView("art-7", null, 999_999_999L);

    assertEquals(3, singles.size());

    assertEquals("CLICK", singles.get(0).type());
    assertEquals("req-rel-2", singles.get(0).recommendationRequestId());
    assertNull(singles.get(0).dwellMs());

    assertEquals("VIEW", singles.get(1).type());
    assertEquals(0L, singles.get(1).dwellMs());

    assertEquals("VIEW", singles.get(2).type());
    assertNull(singles.get(2).recommendationRequestId());
    assertEquals(EventTracker.MAX_DWELL_MS, singles.get(2).dwellMs());
  }

  @Test
  void swallowsNetworkFailuresSilently() {
    EventTracker tracker =
        new EventTracker(
            new EventTracker.EventSink() {
              @Override
              public void sendSingle(TrackEventRequest event) throws IOException {
                throw new IOException("offline");
              }

              @Override
              public void sendBatch(List<TrackEventRequest> events) throws IOException {
                throw new IOException("offline");
              }
            },
            Runnable::run,
            FIXED_CLOCK);

    tracker.trackClick("art-1", null);
    tracker.trackImpressions("catalog", List.of("art-1"), null);
    tracker.trackView("art-1", null, 1200L);
  }
}

package group3.frontend.tracking;

import group3.frontend.api.EngagementApi;
import group3.frontend.api.dto.EngagementDtos.TrackEventRequest;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class EventTracker {
  public static final int MAX_BATCH_SIZE = 100;
  public static final long MAX_DWELL_MS = 86_400_000L;

  public interface EventSink {
    void sendSingle(TrackEventRequest event) throws IOException, InterruptedException;

    void sendBatch(List<TrackEventRequest> events) throws IOException, InterruptedException;
  }

  private final EventSink sink;
  private final Executor executor;
  private final ExecutorService ownedExecutor;
  private final Clock clock;
  private final Set<String> seenImpressions = ConcurrentHashMap.newKeySet();

  public EventTracker(EngagementApi engagementApi) {
    this(
        new EventSink() {
          @Override
          public void sendSingle(TrackEventRequest event)
              throws IOException, InterruptedException {
            engagementApi.trackEvent(event);
          }

          @Override
          public void sendBatch(List<TrackEventRequest> events)
              throws IOException, InterruptedException {
            engagementApi.trackEventBatch(events);
          }
        },
        null,
        Clock.systemUTC());
  }

  public EventTracker(EventSink sink, Executor executor, Clock clock) {
    this.sink = Objects.requireNonNull(sink, "sink");
    this.clock = Objects.requireNonNull(clock, "clock");
    if (executor == null) {
      this.ownedExecutor =
          Executors.newSingleThreadExecutor(
              runnable -> {
                Thread thread = new Thread(runnable, "fashion-store-events");
                thread.setDaemon(true);
                return thread;
              });
      this.executor = this.ownedExecutor;
    } else {
      this.ownedExecutor = null;
      this.executor = executor;
    }
  }

  public void trackImpressions(
      String surfaceKey, List<String> articleIds, String recommendationRequestId) {
    if (articleIds == null || articleIds.isEmpty()) {
      return;
    }
    String normalizedSurface = surfaceKey == null ? "default" : surfaceKey;
    String normalizedRecId = blankToNull(recommendationRequestId);
    String timestamp = clock.instant().toString();

    List<TrackEventRequest> toSend = new ArrayList<>();
    for (String articleId : articleIds) {
      if (articleId == null || articleId.isBlank()) {
        continue;
      }
      String dedupeKey =
          normalizedSurface + "|" + (normalizedRecId == null ? "" : normalizedRecId) + "|" + articleId;
      if (seenImpressions.add(dedupeKey)) {
        toSend.add(
            new TrackEventRequest(
                UUID.randomUUID().toString(),
                "IMPRESSION",
                articleId,
                normalizedRecId,
                timestamp,
                null));
      }
    }
    if (toSend.isEmpty()) {
      return;
    }

    for (int start = 0; start < toSend.size(); start += MAX_BATCH_SIZE) {
      List<TrackEventRequest> chunk =
          List.copyOf(toSend.subList(start, Math.min(toSend.size(), start + MAX_BATCH_SIZE)));
      dispatch(() -> sink.sendBatch(chunk));
    }
  }

  public void trackClick(String articleId, String recommendationRequestId) {
    if (articleId == null || articleId.isBlank()) {
      return;
    }
    TrackEventRequest event =
        new TrackEventRequest(
            UUID.randomUUID().toString(),
            "CLICK",
            articleId,
            blankToNull(recommendationRequestId),
            clock.instant().toString(),
            null);
    dispatch(() -> sink.sendSingle(event));
  }

  public void trackView(String articleId, String recommendationRequestId, long dwellMs) {
    if (articleId == null || articleId.isBlank()) {
      return;
    }
    long clampedDwell = Math.max(0L, Math.min(MAX_DWELL_MS, dwellMs));
    TrackEventRequest event =
        new TrackEventRequest(
            UUID.randomUUID().toString(),
            "VIEW",
            articleId,
            blankToNull(recommendationRequestId),
            clock.instant().toString(),
            clampedDwell);
    dispatch(() -> sink.sendSingle(event));
  }

  public void reset() {
    seenImpressions.clear();
  }

  public void shutdown() {
    if (ownedExecutor != null) {
      ownedExecutor.shutdownNow();
    }
  }

  private void dispatch(ThrowingAction action) {
    try {
      executor.execute(
          () -> {
            try {
              action.run();
            } catch (InterruptedException exception) {
              Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException ignored) {
              // Behavior tracking is best-effort and must never surface errors to shoppers.
            }
          });
    } catch (RuntimeException ignored) {
      // Executor may already be shut down during app exit.
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  @FunctionalInterface
  private interface ThrowingAction {
    void run() throws IOException, InterruptedException;
  }
}

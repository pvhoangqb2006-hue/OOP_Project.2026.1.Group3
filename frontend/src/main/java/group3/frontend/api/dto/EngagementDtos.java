package group3.frontend.api.dto;

import java.util.List;

public final class EngagementDtos {
  private EngagementDtos() {}

  public record TrackEventRequest(
      String eventId,
      String type,
      String articleId,
      String recommendationRequestId,
      String occurredAt,
      Long dwellMs) {}

  public record TrackEventBatchRequest(List<TrackEventRequest> events) {}

  public record EventResult(String eventId, String status, String code) {}

  public record EventBatch(
      List<EventResult> results, int accepted, int duplicates, int rejected) {}
}

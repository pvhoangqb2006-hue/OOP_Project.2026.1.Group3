package group3.frontend.api;

import group3.frontend.api.dto.CatalogDtos.ArticlePage;
import group3.frontend.api.dto.EngagementDtos.EventBatch;
import group3.frontend.api.dto.EngagementDtos.EventResult;
import group3.frontend.api.dto.EngagementDtos.TrackEventBatchRequest;
import group3.frontend.api.dto.EngagementDtos.TrackEventRequest;
import java.io.IOException;
import java.util.List;
import java.util.Objects;

public final class EngagementApi {
  private final ApiClient client;

  public EngagementApi(ApiClient client) {
    this.client = Objects.requireNonNull(client, "client");
  }

  public ArticlePage listFavorites() throws IOException, InterruptedException {
    return client.get("favorites", ArticlePage.class);
  }

  public void addFavorite(String articleId) throws IOException, InterruptedException {
    client.postNoContent("favorites/" + ApiClient.encodePathSegment(articleId), null);
  }

  public void removeFavorite(String articleId) throws IOException, InterruptedException {
    client.deleteNoContent("favorites/" + ApiClient.encodePathSegment(articleId));
  }

  public EventResult trackEvent(TrackEventRequest request)
      throws IOException, InterruptedException {
    return client.post("events", Objects.requireNonNull(request, "request"), EventResult.class);
  }

  public EventBatch trackEventBatch(List<TrackEventRequest> events)
      throws IOException, InterruptedException {
    return client.post(
        "events/batch",
        new TrackEventBatchRequest(Objects.requireNonNull(events, "events")),
        EventBatch.class);
  }
}

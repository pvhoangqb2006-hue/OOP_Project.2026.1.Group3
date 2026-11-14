package group3.presentation.http.tracking;

import group3.support.http.HttpTestSupport;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import static org.junit.jupiter.api.Assertions.*;

/** Ghi sự kiện qua HTTP: chống trùng theo event_id, chặn loại do backend ghi và xử lý lô từng phần. */
class EventHttpTests extends HttpTestSupport {
  @Test
  void eventsAreIdempotentAndBatchReportsEachResult() throws Exception {
    String article = seedProduct();
    Client client = new Client();
    client.bootstrap();
    String now = Instant.now().toString();
    Map<String, Object> view =
        Map.of(
            "event_id", UUID.randomUUID().toString(),
            "type", "VIEW",
            "article_id", article,
            "occurred_at", now,
            "dwell_ms", 1500);
    var first = client.send("POST", "/api/v1/events", view);
    assertEquals(202, first.statusCode(), first.body());
    assertEquals("ACCEPTED", json.readTree(first.body()).get("status").asString());
    var again = client.send("POST", "/api/v1/events", view);
    assertEquals(202, again.statusCode(), again.body());
    assertEquals("DUPLICATE", json.readTree(again.body()).get("status").asString());

    var purchase =
        client.send(
            "POST",
            "/api/v1/events",
            Map.of(
                "event_id", UUID.randomUUID().toString(),
                "type", "PURCHASE",
                "article_id", article,
                "occurred_at", now));
    assertEquals(422, purchase.statusCode(), purchase.body());
    assertEquals("EVENT_TYPE_NOT_ALLOWED", json.readTree(purchase.body()).get("code").asString());

    var batch =
        client.send(
            "POST",
            "/api/v1/events/batch",
            Map.of(
                "events",
                List.of(
                    Map.of(
                        "event_id", UUID.randomUUID().toString(),
                        "type", "IMPRESSION",
                        "article_id", article,
                        "occurred_at", now),
                    Map.of(
                        "event_id", UUID.randomUUID().toString(),
                        "type", "CLICK",
                        "article_id", "missing",
                        "occurred_at", now))));
    assertEquals(200, batch.statusCode(), batch.body());
    JsonNode result = json.readTree(batch.body());
    assertEquals(1, result.get("accepted").asInt());
    assertEquals(1, result.get("rejected").asInt());
    assertEquals("ACCEPTED", result.get("results").get(0).get("status").asString());
    assertEquals("UNKNOWN_PRODUCT", result.get("results").get(1).get("code").asString());
  }
}

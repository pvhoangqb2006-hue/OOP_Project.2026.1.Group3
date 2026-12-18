package group3.infrastructure.recommendation;

import com.sun.net.httpserver.HttpServer;
import group3.support.fixture.BackendFixture;
import group3.application.port.recommendation.RecommendationContext;
import group3.application.port.recommendation.RecommendationException;
import group3.domain.recommendation.RecommendationPlacement;
import group3.shared.json.Json;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử hợp đồng Java–Python bằng máy chủ HTTP giả lập thành phần gợi ý. */
class HttpRecommendationProviderTests {
  private HttpServer server;
  private final AtomicReference<String> received = new AtomicReference<>();

  @AfterEach
  void stop() {
    if (server != null) server.stop(0);
  }

  private HttpRecommendationProvider serve(int status, String body, long delayMillis) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/v1/recommendations",
        exchange -> {
          received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          try {
            Thread.sleep(delayMillis);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(status, bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
    server.setExecutor(
        Executors.newCachedThreadPool(
            task -> {
              Thread thread = new Thread(task);
              thread.setDaemon(true);
              return thread;
            }));
    server.start();
    URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/recommendations");
    return new HttpRecommendationProvider(uri, Duration.ofMillis(300), Duration.ofMillis(500), 1);
  }

  private static RecommendationContext context() {
    var candidate =
        new RecommendationContext.Candidate("p-1", "c-1", "Brand", new BigDecimal("150000.00"), 3);
    return new RecommendationContext(
        "req-1",
        RecommendationPlacement.RELATED,
        "subject-hash",
        new RecommendationContext.Candidate("p-0", "c-1", "Brand", new BigDecimal("100000.00"), 1),
        List.of(),
        List.of("p-0"),
        List.of("c-1"),
        List.of("brand"),
        Map.of("p-1", 2),
        List.of(candidate),
        4);
  }

  private static String reason(HttpRecommendationProvider provider) {
    return assertThrows(RecommendationException.class, () -> provider.recommend(context())).getReason();
  }

  @Test
  void validResponseIsParsedAndRequestFollowsContract() throws Exception {
    var provider =
        serve(
            200,
            "{\"version\":\"1.4.2\",\"items\":[{\"product_id\":\"p-1\",\"score\":0.9,"
                + "\"reason_code\":\"SIMILAR_STYLE\"}],\"fallback\":false,\"processing_ms\":12}",
            0);
    var result = provider.recommend(context());
    assertEquals("1.4.2", result.componentVersion());
    assertEquals("p-1", result.items().getFirst().productId());
    assertEquals(0.9, result.items().getFirst().score(), 1e-9);
    assertNull(result.fallbackReason());
    assertEquals(12, result.processingMillis());
    @SuppressWarnings("unchecked")
    var sent = (Map<String, Object>) Json.parse(received.get());
    assertEquals("RELATED", sent.get("placement"));
    assertEquals("subject-hash", sent.get("subject_id"));
    assertEquals(new BigDecimal("4"), sent.get("limit"));
    assertEquals(1, ((List<?>) sent.get("candidates")).size());
  }

  @Test
  void componentFallbackFlagIsReported() throws Exception {
    var provider =
        serve(200, "{\"version\":\"1.0\",\"items\":[],\"fallback\":true}", 0);
    assertEquals("COMPONENT_FALLBACK", provider.recommend(context()).fallbackReason());
  }

  @Test
  void reusesAcknowledgedCatalogAndResendsAfterEviction() throws Exception {
    var initial = context();
    var catalog = new RecommendationContext.CatalogScope(List.of("p-1"),Map.of(),"catalog-1");
    var context = new RecommendationContext(initial.requestId(),initial.placement(),initial.subjectId(),initial.anchor(),
        initial.cartProductIds(),initial.recentProductIds(),initial.preferredCategoryIds(),initial.preferredBrands(),
        initial.boughtTogether(),initial.candidates(),initial.limit(),null,catalog);
    var calls = new AtomicInteger();
    var bodies = new java.util.concurrent.CopyOnWriteArrayList<Map<?,?>>();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
    server.createContext("/v1/recommendations", exchange -> {
      bodies.add((Map<?,?>)Json.parse(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));
      int call = calls.incrementAndGet();
      byte[] bytes = (call==2 ? "{\"error\":\"UNKNOWN_CATALOG\"}" :
          "{\"version\":\"1.2.0\",\"items\":[],\"catalog_cache_key\":\"catalog-1\"}").getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(call==2 ? 409 : 200,bytes.length);
      exchange.getResponseBody().write(bytes); exchange.close();
    });
    server.start();
    var provider = new HttpRecommendationProvider(URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/v1/recommendations"),Duration.ofMillis(300),Duration.ofSeconds(2),1);
    provider.recommend(context);
    provider.recommend(context);
    provider.recommend(context);
    assertEquals(4,calls.get());
    assertEquals("catalog-1",bodies.get(0).get("catalog_key"));
    assertTrue(bodies.get(0).containsKey("catalog"));
    assertEquals("catalog-1",bodies.get(1).get("catalog_ref"));
    assertFalse(bodies.get(1).containsKey("catalog"));
    assertTrue(bodies.get(2).containsKey("catalog"));
    assertEquals("catalog-1",bodies.get(3).get("catalog_ref"));
  }

  @Test
  void slowServerErrorsAndBadPayloadsAreMappedToReasons() throws Exception {
    assertEquals("TIMEOUT", reason(serve(200, "{\"version\":\"1.0\",\"items\":[]}", 1500)));
    stop();
    assertEquals("UNAVAILABLE", reason(serve(500, "{}", 0)));
    stop();
    assertEquals("INVALID_RESPONSE", reason(serve(200, "not json", 0)));
    stop();
    assertEquals("INCOMPATIBLE_VERSION", reason(serve(200, "{\"version\":\"2.0.0\",\"items\":[]}", 0)));
    stop();
    assertEquals(
        "INVALID_RESPONSE",
        reason(serve(200, "{\"version\":\"1.0\",\"items\":[{\"product_id\":\"p-1\",\"score\":\"high\"}]}", 0)));
    stop();
    assertEquals(
        "INVALID_RESPONSE",
        reason(serve(200, "{\"version\":\"1.0\",\"items\":[{\"product_id\":\"p-1\",\"score\":1,\"reason_code\":\"bad\"}]}", 0)));
    stop();
    String huge = "{\"version\":\"1.0\",\"items\":[],\"pad\":\"" + "x".repeat(70_000) + "\"}";
    String tooLarge = reason(serve(200, huge, 0));
    assertTrue(List.of("INVALID_RESPONSE", "UNAVAILABLE").contains(tooLarge), tooLarge);
  }

  @Test
  void unreachableComponentFallsBackThroughService() throws Exception {
    var f = new BackendFixture();
    var provider = serve(503, "{}", 0);
    var result = f.recommendations(provider).recommend(RecommendationPlacement.HOME, null, 3);
    assertEquals("UNAVAILABLE", result.fallbackReason());
    assertEquals(List.of(f.product), result.items().stream().map(r -> r.product().getId()).toList());
    stop();
    var closed =
        new HttpRecommendationProvider(
            URI.create("http://127.0.0.1:1/v1/recommendations"), Duration.ofMillis(200), Duration.ofMillis(300), 1);
    assertTrue(f.recommendations(closed).recommend(RecommendationPlacement.HOME, null, 3).isFallback());
  }
}

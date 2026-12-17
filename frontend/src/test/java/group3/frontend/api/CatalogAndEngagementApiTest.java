package group3.frontend.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import group3.frontend.api.dto.CatalogDtos.ArticlePage;
import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.Recommendations;
import group3.frontend.api.dto.EngagementDtos.EventBatch;
import group3.frontend.api.dto.EngagementDtos.EventResult;
import group3.frontend.api.dto.EngagementDtos.TrackEventRequest;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CatalogAndEngagementApiTest {
  private HttpServer server;
  private ApiClient client;
  private AuthApi authApi;
  private CatalogApi catalogApi;
  private EngagementApi engagementApi;

  private final AtomicReference<String> lastPathAndQuery = new AtomicReference<>();
  private final AtomicReference<String> lastMethod = new AtomicReference<>();
  private final AtomicReference<String> lastCsrf = new AtomicReference<>();
  private final AtomicReference<String> lastBody = new AtomicReference<>();

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/api/v1/session", this::handleSession);
    server.createContext("/api/v1/catalog/articles", this::handleCatalog);
    server.createContext("/api/v1/recommendations/", this::handleRecommendations);
    server.createContext("/api/v1/favorites", this::handleFavorites);
    server.createContext("/api/v1/events", this::handleEvents);
    server.start();
    client = new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
    authApi = new AuthApi(client);
    catalogApi = new CatalogApi(client);
    engagementApi = new EngagementApi(client);
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void sendsCatalogFilterAndSortQueryParamsAndFetchesDiscoveryEndpoints() throws Exception {
    CatalogFilter filter =
        new CatalogFilter(
            "shirt",
            "cat-1",
            "Demo",
            new BigDecimal("100000"),
            new BigDecimal("300000"),
            "M",
            "Black",
            "PRICE_ASC");
    catalogApi.listArticles(filter, "cur-1", 12);

    String query = lastPathAndQuery.get();
    assertTrue(query.contains("q=shirt"));
    assertTrue(query.contains("category=cat-1"));
    assertTrue(query.contains("brand=Demo"));
    assertTrue(query.contains("min_price=100000"));
    assertTrue(query.contains("max_price=300000"));
    assertTrue(query.contains("size=M"));
    assertTrue(query.contains("color=Black"));
    assertTrue(query.contains("sort=PRICE_ASC"));
    assertTrue(query.contains("cursor=cur-1"));

    ArticlePage similar = catalogApi.listSimilarArticles("a-1");
    assertEquals(1, similar.items().size());
    assertTrue(lastPathAndQuery.get().endsWith("/catalog/articles/a-1/similar"));

    Recommendations related = catalogApi.getRelatedRecommendations("a-1", 4);
    assertEquals("RELATED", related.placement());
    assertTrue(lastPathAndQuery.get().contains("/catalog/articles/a-1/related?limit=4"));

    Recommendations personalized = catalogApi.getPersonalizedRecommendations(4);
    assertEquals("PERSONALIZED", personalized.placement());

    Recommendations cartRecs = catalogApi.getCartRecommendations(4);
    assertEquals("CART", cartRecs.placement());

    catalogApi.listArticles(
        new CatalogFilter("", null, null, null, null, null, "Black", null), null, 6);
    String colorQuery = lastPathAndQuery.get();
    assertTrue(colorQuery.contains("color=Black"));
    assertTrue(!colorQuery.contains("category="));
    assertTrue(!colorQuery.contains("sort="));

    catalogApi.listArticles(
        new CatalogFilter("", "cat-1", null, null, null, null, null, null), null, 6);
    String categoryQuery = lastPathAndQuery.get();
    assertTrue(categoryQuery.contains("category=cat-1"));
    assertTrue(!categoryQuery.contains("color="));

    catalogApi.listArticles(
        new CatalogFilter("", null, null, null, null, null, null, "BEST_SELLING"), null, 6);
    assertTrue(lastPathAndQuery.get().contains("sort=BEST_SELLING"));

    catalogApi.listArticles(
        new CatalogFilter("", null, null, null, null, null, null, "NEWEST"), null, 6);
    assertTrue(lastPathAndQuery.get().contains("sort=NEWEST"));
  }

  @Test
  void listsAddsAndRemovesFavoritesWithCsrf() throws Exception {
    authApi.bootstrapSession();

    ArticlePage list = engagementApi.listFavorites();
    assertEquals(1, list.items().size());

    engagementApi.addFavorite("a-1");
    assertEquals("POST", lastMethod.get());
    assertEquals("csrf-eng-1", lastCsrf.get());

    engagementApi.removeFavorite("a-1");
    assertEquals("DELETE", lastMethod.get());
    assertEquals("csrf-eng-1", lastCsrf.get());
  }

  @Test
  void sendsSingleAndBatchBehaviorEventsWithSnakeCaseFields() throws Exception {
    authApi.bootstrapSession();

    EventResult single =
        engagementApi.trackEvent(
            new TrackEventRequest(
                "00000000-0000-0000-0000-000000000001",
                "VIEW",
                "a-1",
                "rec-1",
                "2026-12-06T10:30:00Z",
                4500L));
    assertEquals("ACCEPTED", single.status());
    assertEquals("csrf-eng-1", lastCsrf.get());
    assertTrue(lastBody.get().contains("\"dwell_ms\":4500"));
    assertTrue(lastBody.get().contains("\"recommendation_request_id\":\"rec-1\""));

    EventBatch batch =
        engagementApi.trackEventBatch(
            List.of(
                new TrackEventRequest(
                    "00000000-0000-0000-0000-000000000002",
                    "IMPRESSION",
                    "a-1",
                    null,
                    "2026-12-06T10:30:00Z",
                    null)));
    assertEquals(1, batch.accepted());
    assertTrue(!lastBody.get().contains("dwell_ms"));
  }

  private void handleSession(HttpExchange exchange) throws IOException {
    respond(
        exchange,
        200,
        """
        {"session_id":"s-1","csrf_token":"csrf-eng-1","authenticated":false,"profile_id":"p-1"}
        """);
  }

  private void handleCatalog(HttpExchange exchange) throws IOException {
    recordRequest(exchange);
    String path = exchange.getRequestURI().getPath();
    if (path.endsWith("/related")) {
      respond(
          exchange,
          200,
          """
          {"request_id":"r-rel","placement":"RELATED","model_version":"rules-1.0","fallback":false,"fallback_reason":null,"items":[]}
          """);
    } else if (path.endsWith("/similar")) {
      respond(
          exchange,
          200,
          """
          {"items":[{"article_id":"a-2","title":"Similar shirt","image_url":null,"price":{"amount":"150000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true}],"next_cursor":null}
          """);
    } else {
      respond(exchange, 200, "{\"items\":[],\"next_cursor\":null,\"catalog_revision\":\"1\"}");
    }
  }

  private void handleRecommendations(HttpExchange exchange) throws IOException {
    recordRequest(exchange);
    String path = exchange.getRequestURI().getPath();
    String placement = path.endsWith("/cart") ? "CART" : "PERSONALIZED";
    respond(
        exchange,
        200,
        """
        {"request_id":"r-1","placement":"%s","model_version":"rules-1.0","fallback":false,"fallback_reason":null,"items":[]}
        """
            .formatted(placement));
  }

  private void handleFavorites(HttpExchange exchange) throws IOException {
    recordRequest(exchange);
    if ("GET".equals(exchange.getRequestMethod())) {
      respond(
          exchange,
          200,
          """
          {"items":[{"article_id":"a-1","title":"Saved shirt","image_url":null,"price":{"amount":"149000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true}],"next_cursor":null}
          """);
    } else {
      exchange.sendResponseHeaders(204, -1);
      exchange.close();
    }
  }

  private void handleEvents(HttpExchange exchange) throws IOException {
    recordRequest(exchange);
    if (exchange.getRequestURI().getPath().endsWith("/batch")) {
      respond(
          exchange,
          200,
          """
          {"results":[{"event_id":"00000000-0000-0000-0000-000000000002","status":"ACCEPTED","code":null}],"accepted":1,"duplicates":0,"rejected":0}
          """);
    } else {
      respond(
          exchange,
          202,
          """
          {"event_id":"00000000-0000-0000-0000-000000000001","status":"ACCEPTED","code":null}
          """);
    }
  }

  private void recordRequest(HttpExchange exchange) throws IOException {
    lastMethod.set(exchange.getRequestMethod());
    lastCsrf.set(exchange.getRequestHeaders().getFirst("X-CSRF-TOKEN"));
    lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    String query = exchange.getRequestURI().getRawQuery();
    lastPathAndQuery.set(
        exchange.getRequestURI().getPath() + (query == null ? "" : "?" + query));
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(status, bytes.length);
    try (var output = exchange.getResponseBody()) {
      output.write(bytes);
    }
  }
}

package group3.frontend.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import group3.frontend.api.ApiClient.ApiResponse;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.CatalogPage;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApiClientTest {
  private HttpServer server;
  private ApiClient client;
  private AuthApi authApi;
  private CatalogApi catalogApi;
  private final AtomicReference<String> lastCookie = new AtomicReference<>();
  private final AtomicReference<String> lastQuery = new AtomicReference<>();
  private final AtomicReference<String> lastCsrf = new AtomicReference<>();
  private final AtomicReference<String> lastIfMatch = new AtomicReference<>();
  private final AtomicReference<String> lastIdempotencyKey = new AtomicReference<>();
  private final AtomicReference<String> lastBody = new AtomicReference<>();

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/api/v1/session", this::session);
    server.createContext("/api/v1/catalog/articles", this::catalog);
    server.createContext("/api/v1/cart/items/sku-1", this::cartItem);
    server.createContext("/api/v1/favorites/shirt-1", this::favorite);
    server.start();
    client = new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
    authApi = new AuthApi(client);
    catalogApi = new CatalogApi(client);
  }

  @AfterEach
  void stopServer() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void bootstrapsSessionAndKeepsCookieForCatalogRequests() throws Exception {
    var session = authApi.bootstrapSession();
    CatalogPage page = catalogApi.listArticles("linen & co", "next/cursor", 12);

    assertEquals("session-public-id", session.sessionId());
    assertEquals("csrf-value", client.csrfToken());
    assertFalse(session.authenticated());
    assertEquals("article-1", page.items().getFirst().articleId());
    assertEquals("linen & co", queryParameter(lastQuery.get(), "q"));
    assertEquals("next/cursor", queryParameter(lastQuery.get(), "cursor"));
    assertNotNull(lastCookie.get());
    assertTrue(lastCookie.get().contains("JSESSIONID=demo-session"));
    assertTrue(
        client.sessionCookies().stream().anyMatch(cookie -> cookie.getName().equals("profile_token")));
  }

  @Test
  void parsesProductDetailAndMoneyFromSnakeCaseContract() throws Exception {
    authApi.bootstrapSession();
    ArticleDetail detail = catalogApi.getArticle("shirt-1");

    assertEquals("shirt-1", detail.articleId());
    assertEquals("Cotton shirt", detail.title());
    assertEquals("125000.00", detail.price().amount());
    assertEquals("M", detail.skus().getFirst().size());
    assertEquals("Tops", detail.category().name());
    assertTrue(detail.purchasable());
  }

  @Test
  void reportsBackendProblemCodeAndRequestId() throws Exception {
    authApi.bootstrapSession();

    ApiException exception =
        assertThrows(ApiException.class, () -> catalogApi.getArticle("missing"));

    assertEquals(404, exception.statusCode());
    assertEquals("RESOURCE_NOT_FOUND", exception.code());
    assertEquals("req-123", exception.requestId());
    assertFalse(exception.retryable());
    assertEquals("The requested item could not be found.", exception.friendlyMessage());
  }

  @Test
  void sendsCsrfIfMatchIdempotencyHeadersAndCapturesEtag() throws Exception {
    authApi.bootstrapSession();
    ApiResponse<Map> response =
        client.putWithResponse(
            "cart/items/sku-1",
            Map.of("quantity", 2),
            Map.class,
            Map.of("If-Match", "\"1\"", "Idempotency-Key", "idem-1"));

    assertEquals(200, response.statusCode());
    assertEquals("\"2\"", response.etag().orElse(null));
    assertEquals("csrf-value", lastCsrf.get());
    assertEquals("\"1\"", lastIfMatch.get());
    assertEquals("idem-1", lastIdempotencyKey.get());
    assertEquals("{\"quantity\":2}", lastBody.get());
  }

  @Test
  void supports204NoContentMutationsWithCsrfHeader() throws Exception {
    authApi.bootstrapSession();
    client.postNoContent("favorites/shirt-1", null);
    assertEquals("csrf-value", lastCsrf.get());

    client.deleteNoContent("favorites/shirt-1");
    assertEquals("csrf-value", lastCsrf.get());
  }

  private void session(HttpExchange exchange) throws IOException {
    exchange.getResponseHeaders().add("Set-Cookie", "JSESSIONID=demo-session; Path=/; HttpOnly");
    exchange.getResponseHeaders().add("Set-Cookie", "profile_token=guest-token; Path=/; HttpOnly");
    respond(
        exchange,
        200,
        """
        {"session_id":"session-public-id","csrf_token":"csrf-value","authenticated":false,"profile_id":"guest-1"}
        """);
  }

  private void catalog(HttpExchange exchange) throws IOException {
    lastCookie.set(exchange.getRequestHeaders().getFirst("Cookie"));
    lastQuery.set(exchange.getRequestURI().getRawQuery());
    if (exchange.getRequestURI().getPath().endsWith("/missing")) {
      respond(
          exchange,
          404,
          """
          {"status":404,"code":"RESOURCE_NOT_FOUND","request_id":"req-123","retryable":false}
          """);
    } else if (exchange.getRequestURI().getPath().endsWith("/shirt-1")) {
      respond(
          exchange,
          200,
          """
          {
            "article_id":"shirt-1","title":"Cotton shirt","description":"Soft cotton",
            "image_url":null,"price":{"amount":"125000.00","currency":"VND"},
            "availability":"IN_STOCK","purchasable":true,
            "skus":[{"sku_id":"sku-1","size":"M","color":"Blue","price":{"amount":"125000.00","currency":"VND"},"availability":"IN_STOCK","available_quantity":4}],
            "brand":"Demo","category":{"category_id":"tops","name":"Tops"},"images":[]
          }
          """);
    } else {
      respond(
          exchange,
          200,
          """
          {
            "items":[{"article_id":"article-1","title":"Linen shirt","image_url":null,
              "price":{"amount":"125000.00","currency":"VND"},"price_kind":"FROM",
              "availability":"IN_STOCK","purchasable":true}],
            "next_cursor":null,"catalog_revision":"1"
          }
          """);
    }
  }

  private void cartItem(HttpExchange exchange) throws IOException {
    lastCsrf.set(exchange.getRequestHeaders().getFirst("X-CSRF-TOKEN"));
    lastIfMatch.set(exchange.getRequestHeaders().getFirst("If-Match"));
    lastIdempotencyKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
    lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    exchange.getResponseHeaders().set("ETag", "\"2\"");
    respond(exchange, 200, "{\"revision\":\"2\"}");
  }

  private void favorite(HttpExchange exchange) throws IOException {
    lastCsrf.set(exchange.getRequestHeaders().getFirst("X-CSRF-TOKEN"));
    exchange.sendResponseHeaders(204, -1);
    exchange.close();
  }

  private static String queryParameter(String query, String name) {
    for (String part : query.split("&")) {
      String[] keyValue = part.split("=", 2);
      if (keyValue[0].equals(name)) {
        return java.net.URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8);
      }
    }
    return null;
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

package group3.frontend.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import group3.frontend.api.dto.CommerceDtos.Address;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import group3.frontend.api.dto.CommerceDtos.CheckoutRequest;
import group3.frontend.api.dto.CommerceDtos.Order;
import group3.frontend.api.dto.CommerceDtos.OrderPage;
import group3.frontend.api.dto.CommerceDtos.Refund;
import group3.frontend.api.dto.CommerceDtos.RefundPage;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommerceApiTest {
  private HttpServer server;
  private ApiClient client;
  private AuthApi authApi;
  private CommerceApi commerceApi;

  private final AtomicReference<String> lastMethod = new AtomicReference<>();
  private final AtomicReference<String> lastCsrf = new AtomicReference<>();
  private final AtomicReference<String> lastIfMatch = new AtomicReference<>();
  private final AtomicReference<String> lastIdempotencyKey = new AtomicReference<>();
  private final AtomicReference<String> lastBody = new AtomicReference<>();

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/api/v1/session", this::handleSession);
    server.createContext("/api/v1/cart/items/sku-1", this::handleCartItem);
    server.createContext("/api/v1/cart", this::handleCart);
    server.createContext("/api/v1/orders", this::handleOrders);
    server.createContext("/api/v1/refund-requests", this::handleRefunds);
    server.start();
    client = new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
    authApi = new AuthApi(client);
    commerceApi = new CommerceApi(client);
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void readsCartEtagUpdatesRemovesAndPlacesOrderWithIdempotencyKey() throws Exception {
    authApi.bootstrapSession();

    CartSnapshot initial = commerceApi.getCart();
    assertEquals("\"1-abc\"", initial.etag());
    assertEquals("\"1-abc\"", initial.ifMatchValue());
    assertEquals("quote-1", initial.cart().quoteToken());
    assertEquals(1, initial.cart().totalQuantity());

    CartSnapshot updated =
        commerceApi.setCartItemQuantity("sku-1", 3, initial.ifMatchValue(), "idem-put-1");
    assertEquals("PUT", lastMethod.get());
    assertEquals("csrf-1", lastCsrf.get());
    assertEquals("\"1-abc\"", lastIfMatch.get());
    assertEquals("idem-put-1", lastIdempotencyKey.get());
    assertEquals("{\"quantity\":3}", lastBody.get());
    assertEquals(3, updated.cart().quantityForSku("sku-1"));
    assertEquals("\"2\"", updated.etag());

    CartSnapshot removed =
        commerceApi.removeCartItem("sku-1", updated.ifMatchValue(), "idem-del-1");
    assertEquals("DELETE", lastMethod.get());
    assertEquals("\"2\"", lastIfMatch.get());
    assertEquals("idem-del-1", lastIdempotencyKey.get());
    assertEquals(0, removed.cart().totalQuantity());

    Order order =
        commerceApi.placeOrder(
            new CheckoutRequest(
                "1",
                "quote-1",
                new Address("Demo buyer", "0901000003", "Demo street", "Ha Noi"),
                "COD",
                "SAVE10"),
            "idem-order-1");
    assertEquals("POST", lastMethod.get());
    assertEquals("csrf-1", lastCsrf.get());
    assertEquals("idem-order-1", lastIdempotencyKey.get());
    assertTrue(lastBody.get().contains("\"expected_cart_revision\":\"1\""));
    assertTrue(lastBody.get().contains("\"quote_token\":\"quote-1\""));
    assertTrue(lastBody.get().contains("\"voucher_code\":\"SAVE10\""));
    assertEquals("ord-1", order.orderId());
    assertEquals("DEMO", order.mode());
    assertEquals("CONFIRMED", order.status());
    assertFalse(order.lines().isEmpty());
  }

  @Test
  void listsOrdersFetchesDetailRetriesPaymentCancelsAndRequestsRefunds() throws Exception {
    authApi.bootstrapSession();

    OrderPage page = commerceApi.listMyOrders("cur-9", 10);
    assertEquals(1, page.items().size());
    assertEquals("ord-1", page.items().getFirst().orderId());

    Order detail = commerceApi.getMyOrder("ord-1");
    assertEquals("ord-1", detail.orderId());

    Order paid = commerceApi.retryOrderPayment("ord-1");
    assertEquals("PAID", paid.paymentStatus());
    assertEquals("csrf-1", lastCsrf.get());

    Order cancelled = commerceApi.cancelMyOrder("ord-1");
    assertEquals("CANCELLED", cancelled.status());

    Refund created = commerceApi.requestRefund("ord-1", "Size did not fit");
    assertEquals("ref-1", created.refundId());
    assertEquals("PENDING", created.status());
    assertTrue(lastBody.get().contains("\"reason\":\"Size did not fit\""));

    RefundPage refunds = commerceApi.listMyRefundRequests();
    assertEquals(1, refunds.items().size());
    assertEquals("ref-1", refunds.items().getFirst().refundId());
  }

  private void handleSession(HttpExchange exchange) throws IOException {
    respond(
        exchange,
        200,
        """
        {"session_id":"s-1","csrf_token":"csrf-1","authenticated":true}
        """);
  }

  private void handleCart(HttpExchange exchange) throws IOException {
    exchange.getResponseHeaders().set("ETag", "\"1-abc\"");
    respond(
        exchange,
        200,
        """
        {
          "cart_id":"c-1","revision":"1","currency":"VND",
          "total":{"amount":"149000.00","currency":"VND"},
          "quote_token":"quote-1","quote_expires_at":"2026-12-06T17:10:00Z",
          "lines":[{"sku_id":"sku-1","article_id":"a-1","title":"Demo shirt","quantity":1,
            "unit_price":{"amount":"149000.00","currency":"VND"},
            "line_total":{"amount":"149000.00","currency":"VND"},"purchasable":true}]
        }
        """);
  }

  private void handleCartItem(HttpExchange exchange) throws IOException {
    capture(exchange);
    if ("PUT".equals(exchange.getRequestMethod())) {
      exchange.getResponseHeaders().set("ETag", "\"2\"");
      respond(
          exchange,
          200,
          """
          {
            "cart_id":"c-1","revision":"2","currency":"VND",
            "total":{"amount":"447000.00","currency":"VND"},
            "quote_token":null,"quote_expires_at":null,
            "lines":[{"sku_id":"sku-1","article_id":"a-1","title":"Demo shirt","quantity":3,
              "unit_price":{"amount":"149000.00","currency":"VND"},
              "line_total":{"amount":"447000.00","currency":"VND"},"purchasable":true}]
          }
          """);
    } else {
      exchange.getResponseHeaders().set("ETag", "\"3\"");
      respond(
          exchange,
          200,
          """
          {
            "cart_id":"c-1","revision":"3","currency":"VND",
            "total":{"amount":"0.00","currency":"VND"},
            "quote_token":null,"quote_expires_at":null,"lines":[]
          }
          """);
    }
  }

  private void handleOrders(HttpExchange exchange) throws IOException {
    capture(exchange);
    String path = exchange.getRequestURI().getPath();
    if ("GET".equals(exchange.getRequestMethod()) && path.endsWith("/orders")) {
      respond(
          exchange,
          200,
          """
          {"items":[%s],"next_cursor":null}
          """
              .formatted(orderJson("CONFIRMED", "UNPAID")));
    } else if ("GET".equals(exchange.getRequestMethod()) && path.endsWith("/ord-1")) {
      respond(exchange, 200, orderJson("CONFIRMED", "UNPAID"));
    } else if (path.endsWith("/payment")) {
      respond(exchange, 200, orderJson("CONFIRMED", "PAID"));
    } else if (path.endsWith("/cancel")) {
      respond(exchange, 200, orderJson("CANCELLED", "UNPAID"));
    } else if (path.endsWith("/refund-requests")) {
      respond(
          exchange,
          201,
          """
          {"refund_id":"ref-1","order_id":"ord-1","reason":"Size did not fit","status":"PENDING","note":null,"amount":{"amount":"164100.00","currency":"VND"},"created_at":"2026-12-06T17:05:00Z"}
          """);
    } else {
      respond(exchange, 201, orderJson("CONFIRMED", "UNPAID"));
    }
  }

  private void handleRefunds(HttpExchange exchange) throws IOException {
    capture(exchange);
    respond(
        exchange,
        200,
        """
        {"items":[{"refund_id":"ref-1","order_id":"ord-1","reason":"Size did not fit","status":"PENDING","note":null,"amount":{"amount":"164100.00","currency":"VND"},"created_at":"2026-12-06T17:05:00Z"}],"next_cursor":null}
        """);
  }

  private static String orderJson(String status, String paymentStatus) {
    return """
        {
          "order_id":"ord-1","status":"%s","mode":"DEMO","payment_status":"%s",
          "payment_method":"COD","created_at":"2026-12-06T17:01:00Z",
          "subtotal":{"amount":"149000.00","currency":"VND"},
          "discount":{"amount":"14900.00","currency":"VND"},
          "shipping_fee":{"amount":"30000.00","currency":"VND"},
          "total":{"amount":"164100.00","currency":"VND"},
          "voucher_code":"SAVE10",
          "shipping_address":{"receiver_name":"Demo buyer","phone":"0901000003","street":"Demo street","city":"Ha Noi"},
          "shipment":null,
          "lines":[{"sku_id":"sku-1","article_id":"a-1","title":"Demo shirt","quantity":1,
            "unit_price":{"amount":"149000.00","currency":"VND"},
            "line_total":{"amount":"149000.00","currency":"VND"}}]
        }
        """
        .formatted(status, paymentStatus);
  }

  private void capture(HttpExchange exchange) throws IOException {
    lastMethod.set(exchange.getRequestMethod());
    lastCsrf.set(exchange.getRequestHeaders().getFirst("X-CSRF-TOKEN"));
    lastIfMatch.set(exchange.getRequestHeaders().getFirst("If-Match"));
    lastIdempotencyKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
    lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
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

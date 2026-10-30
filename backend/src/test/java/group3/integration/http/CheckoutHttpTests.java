package group3.integration.http;

import group3.support.http.HttpTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử HTTP riêng cho CheckoutHttp. */
class CheckoutHttpTests extends HttpTestSupport {
  @Test
  void authenticationCsrfCheckoutOwnershipAndLogoutWorkOverHttp() throws Exception {
    String article = seedProduct();
    String sku = tx.read(() -> products.getById(article).getVariants().getFirst().getId());
    Client first = new Client();
    first.registerAndLogin();
    var current = first.send("GET", "/api/v1/cart", null);
    assertEquals(200, current.statusCode(), current.body());
    String revision = json.readTree(current.body()).get("revision").asString();
    var changed =
        first.send(
            "PUT",
            "/api/v1/cart/items/" + sku,
            Map.of("quantity", 2),
            Map.of("If-Match", "\"" + revision + "\"", "Idempotency-Key", "http-cart"));
    assertEquals(200, changed.statusCode(), changed.body());
    var quoted = json.readTree(first.send("GET", "/api/v1/cart", null).body());
    var order =
        first.send(
            "POST",
            "/api/v1/orders",
            Map.of(
                "expected_cart_revision",
                quoted.get("revision").asString(),
                "quote_token",
                quoted.get("quote_token").asString(),
                "address",
                Map.of(
                    "receiver_name",
                    "Buyer",
                    "phone",
                    "0901000003",
                    "street",
                    "Street",
                    "city",
                    "City"),
                "payment_method",
                "COD"),
            Map.of("Idempotency-Key", "http-order"));
    assertEquals(201, order.statusCode(), order.body());
    JsonNode orderBody = json.readTree(order.body());
    assertEquals("DEMO", orderBody.get("mode").asString());
    assertEquals("CONFIRMED", orderBody.get("status").asString());
    assertTrue(order.headers().firstValue("X-Request-Id").isPresent());
    Client second = new Client();
    second.registerAndLogin();
    var forbidden =
        second.send("GET", "/api/v1/orders/" + orderBody.get("order_id").asString(), null);
    assertEquals(404, forbidden.statusCode(), forbidden.body());
    assertTrue(
        forbidden
            .headers()
            .firstValue("Content-Type")
            .orElse("")
            .contains("application/problem+json"));
    var logout = first.send("POST", "/api/v1/auth/logout", Map.of());
    assertEquals(200, logout.statusCode(), logout.body());
    assertEquals(401, first.send("GET", "/api/v1/cart", null).statusCode());
  }
}

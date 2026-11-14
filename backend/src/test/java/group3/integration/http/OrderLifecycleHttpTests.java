package group3.integration.http;

import group3.support.http.HttpTestSupport;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import static org.junit.jupiter.api.Assertions.*;

/** Vòng đời đơn qua HTTP: khách đặt và xem đơn theo trang, nhân viên giao, quản lý duyệt hoàn tiền. */
class OrderLifecycleHttpTests extends HttpTestSupport {
  @Test
  void prepaidOrderIsShippedDeliveredAndRefunded() throws Exception {
    String article = seedProduct();
    String sku = tx.read(() -> products.getById(article).getVariants().getFirst().getId());
    Client customer = new Client();
    customer.registerAndLogin();
    String orderId = checkout(customer, sku, "CARD");
    JsonNode placed = json.readTree(customer.send("GET", "/api/v1/orders/" + orderId, null).body());
    assertEquals("CONFIRMED", placed.get("status").asString());
    assertEquals("PAID", placed.get("payment_status").asString());
    assertEquals("CARD", placed.get("payment_method").asString());

    Client manager = new Client();
    assertEquals(200, manager.login(seedManager(), password).statusCode());
    var shipment = manager.send("POST", "/api/v1/admin/orders/" + orderId + "/shipments", Map.of());
    assertEquals(201, shipment.statusCode(), shipment.body());
    assertFalse(json.readTree(shipment.body()).get("tracking_number").asString().isBlank());
    var delivered = manager.send("POST", "/api/v1/admin/orders/" + orderId + "/delivery", Map.of());
    assertEquals(204, delivered.statusCode(), delivered.body());

    var refund =
        customer.send(
            "POST",
            "/api/v1/orders/" + orderId + "/refund-requests",
            Map.of("reason", "Wrong size"));
    assertEquals(201, refund.statusCode(), refund.body());
    String refundId = json.readTree(refund.body()).get("refund_id").asString();
    var approved =
        manager.send(
            "POST",
            "/api/v1/admin/refund-requests/" + refundId + "/approve",
            Map.of("note", "Approved"));
    assertEquals(204, approved.statusCode(), approved.body());

    JsonNode refunded = json.readTree(customer.send("GET", "/api/v1/orders/" + orderId, null).body());
    assertEquals("REFUNDED", refunded.get("status").asString());
    assertEquals("REFUNDED", refunded.get("payment_status").asString());
    JsonNode requests = json.readTree(customer.send("GET", "/api/v1/refund-requests", null).body());
    assertEquals(1, requests.get("items").size());
    assertEquals("APPROVED", requests.get("items").get(0).get("status").asString());
    assertEquals(10, (int) tx.read(() -> products.getById(article).getVariants().getFirst().getStock()));
  }

  @Test
  void customerOrdersArePagedWithCursor() throws Exception {
    String article = seedProduct();
    String sku = tx.read(() -> products.getById(article).getVariants().getFirst().getId());
    Client customer = new Client();
    customer.registerAndLogin();
    Set<String> placed = Set.of(checkout(customer, sku, "COD"), checkout(customer, sku, "COD"));
    JsonNode first = json.readTree(customer.send("GET", "/api/v1/orders?limit=1", null).body());
    assertEquals(1, first.get("items").size());
    String cursor = URLEncoder.encode(first.get("next_cursor").asString(), StandardCharsets.UTF_8);
    JsonNode second =
        json.readTree(customer.send("GET", "/api/v1/orders?limit=1&cursor=" + cursor, null).body());
    assertEquals(1, second.get("items").size());
    assertTrue(second.path("next_cursor").isNull() || second.path("next_cursor").isMissingNode());
    Set<String> listed = new HashSet<>();
    listed.add(first.get("items").get(0).get("order_id").asString());
    listed.add(second.get("items").get(0).get("order_id").asString());
    assertEquals(placed, listed);
    var invalid = customer.send("GET", "/api/v1/orders?limit=1&cursor=not-a-cursor", null);
    assertEquals(422, invalid.statusCode(), invalid.body());
    assertEquals("INVALID_CURSOR", json.readTree(invalid.body()).get("code").asString());
  }

  /** Đặt số lượng 1 cho SKU, lấy báo giá mới rồi đặt hàng; trả ID đơn. */
  private String checkout(Client customer, String sku, String paymentMethod) throws Exception {
    var cart = customer.send("GET", "/api/v1/cart", null);
    assertEquals(200, cart.statusCode(), cart.body());
    var changed =
        customer.send(
            "PUT",
            "/api/v1/cart/items/" + sku,
            Map.of("quantity", 1),
            Map.of(
                "If-Match",
                cart.headers().firstValue("ETag").orElseThrow(),
                "Idempotency-Key",
                UUID.randomUUID().toString()));
    assertEquals(200, changed.statusCode(), changed.body());
    JsonNode quoted = json.readTree(customer.send("GET", "/api/v1/cart", null).body());
    var order =
        customer.send(
            "POST",
            "/api/v1/orders",
            Map.of(
                "expected_cart_revision",
                quoted.get("revision").asString(),
                "quote_token",
                quoted.get("quote_token").asString(),
                "address",
                Map.of(
                    "receiver_name", "Buyer",
                    "phone", "0901000003",
                    "street", "Street",
                    "city", "City"),
                "payment_method",
                paymentMethod),
            Map.of("Idempotency-Key", UUID.randomUUID().toString()));
    assertEquals(201, order.statusCode(), order.body());
    return json.readTree(order.body()).get("order_id").asString();
  }
}

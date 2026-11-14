package group3.presentation.http.commerce;

import group3.support.http.HttpTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Giao thức ETag/If-Match và kiểm tra revision của API giỏ hàng. */
class CartHttpTests extends HttpTestSupport {
  @Test
  void revalidatingCartReturnsANewQuoteEvenWhenRevisionIsUnchanged() throws Exception {
    Client client = new Client();
    client.registerAndLogin();
    var first = client.send("GET", "/api/v1/cart", null);
    String etag = first.headers().firstValue("ETag").orElseThrow();
    var refreshed = client.send("GET", "/api/v1/cart", null, Map.of("If-None-Match", etag));
    assertEquals(200, refreshed.statusCode());
    assertNotEquals(etag, refreshed.headers().firstValue("ETag").orElseThrow());
    assertTrue(refreshed.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
    assertEquals(json.readTree(first.body()).get("revision"), json.readTree(refreshed.body()).get("revision"));
    assertNotEquals(
        json.readTree(first.body()).get("quote_token"), json.readTree(refreshed.body()).get("quote_token"));
  }

  @Test
  void etagProtectsCartAndMalformedQuotesCannotBeUsedAsRevision() throws Exception {
    String article = seedProduct();
    String sku = tx.read(() -> products.getById(article).getVariants().getFirst().getId());
    Client client = new Client();
    client.registerAndLogin();
    var cart = client.send("GET", "/api/v1/cart", null);
    String etag = cart.headers().firstValue("ETag").orElseThrow();
    assertEquals(200, client.send("PUT", "/api/v1/cart/items/" + sku, Map.of("quantity", 1),
        Map.of("If-Match", etag, "Idempotency-Key", "valid")).statusCode());
    var stale = client.send("PUT", "/api/v1/cart/items/" + sku, Map.of("quantity", 2),
        Map.of("If-Match", etag, "Idempotency-Key", "stale"));
    assertEquals(412, stale.statusCode());
    var malformed = client.send("PUT", "/api/v1/cart/items/" + sku, Map.of("quantity", 2),
        Map.of("If-Match", "1\"\"", "Idempotency-Key", "malformed"));
    assertEquals(422, malformed.statusCode());
    assertEquals("INVALID_REVISION", json.readTree(malformed.body()).get("code").asString());
  }
}

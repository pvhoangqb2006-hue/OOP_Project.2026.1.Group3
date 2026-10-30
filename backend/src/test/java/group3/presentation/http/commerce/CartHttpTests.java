package group3.presentation.http.commerce;

import group3.support.http.HttpTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Giao thức ETag/If-Match và kiểm tra revision của API giỏ hàng. */
class CartHttpTests extends HttpTestSupport {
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

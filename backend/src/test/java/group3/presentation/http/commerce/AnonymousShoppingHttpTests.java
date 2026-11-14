package group3.presentation.http.commerce;

import group3.support.http.HttpTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import static org.junit.jupiter.api.Assertions.*;

/** Khách ẩn danh dùng giỏ và danh sách yêu thích qua cookie hồ sơ; dữ liệu được gộp khi đăng nhập. */
class AnonymousShoppingHttpTests extends HttpTestSupport {
  @Test
  void anonymousCartAndFavoritesAreMergedIntoAccountOnLogin() throws Exception {
    String article = seedProduct();
    String sku = tx.read(() -> products.getById(article).getVariants().getFirst().getId());
    Client client = new Client();
    JsonNode session = client.bootstrap();
    assertFalse(session.get("authenticated").asBoolean());
    assertFalse(session.get("profile_id").asString().isBlank());
    assertTrue(client.cookie("profile_token").isPresent());
    var cart = client.send("GET", "/api/v1/cart", null);
    assertEquals(200, cart.statusCode(), cart.body());
    JsonNode anonymousQuote = json.readTree(cart.body()).path("quote_token");
    assertTrue(anonymousQuote.isNull() || anonymousQuote.isMissingNode());
    var added =
        client.send(
            "PUT",
            "/api/v1/cart/items/" + sku,
            Map.of("quantity", 2),
            Map.of(
                "If-Match",
                cart.headers().firstValue("ETag").orElseThrow(),
                "Idempotency-Key",
                "anonymous-cart"));
    assertEquals(200, added.statusCode(), added.body());
    assertEquals(204, client.send("POST", "/api/v1/favorites/" + article, null).statusCode());
    assertEquals(
        session.get("profile_id").asString(), client.bootstrap().get("profile_id").asString());

    client.registerAndLogin();
    assertTrue(client.cookie("profile_token").isEmpty());
    JsonNode merged = json.readTree(client.send("GET", "/api/v1/cart", null).body());
    assertEquals(1, merged.get("lines").size());
    assertEquals(sku, merged.get("lines").get(0).get("sku_id").asString());
    assertEquals(2, merged.get("lines").get(0).get("quantity").asInt());
    assertFalse(merged.get("quote_token").isNull());
    JsonNode favorites = json.readTree(client.send("GET", "/api/v1/favorites", null).body());
    assertEquals(1, favorites.get("items").size());
    assertEquals(article, favorites.get("items").get(0).get("article_id").asString());
  }

  @Test
  void sessionWithoutProfileCannotUseCart() throws Exception {
    Client client = new Client();
    var response = client.send("GET", "/api/v1/cart", null);
    assertEquals(401, response.statusCode(), response.body());
    assertEquals("AUTHENTICATION_REQUIRED", json.readTree(response.body()).get("code").asString());
  }
}

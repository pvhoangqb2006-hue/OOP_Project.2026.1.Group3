package group3.presentation.http.recommendation;

import group3.support.http.HttpTestSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import static org.junit.jupiter.api.Assertions.*;

/** Gợi ý công khai qua HTTP: có mã yêu cầu, chỉ trả sản phẩm mua được và không lặp sản phẩm gốc. */
class RecommendationHttpTests extends HttpTestSupport {
  @Test
  void homeAndRelatedRecommendationsArePublic() throws Exception {
    String article = seedProduct();
    seedProduct();
    Client client = new Client();
    var home = client.send("GET", "/api/v1/recommendations/home?limit=5", null);
    assertEquals(200, home.statusCode(), home.body());
    JsonNode body = json.readTree(home.body());
    assertEquals("HOME", body.get("placement").asString());
    assertFalse(body.get("request_id").asString().isBlank());
    assertFalse(body.get("fallback").asBoolean());
    JsonNode items = body.get("items");
    assertTrue(items.size() >= 1 && items.size() <= 5);
    for (int i = 0; i < items.size(); i++)
      assertTrue(items.get(i).get("article").get("purchasable").asBoolean());

    var related = client.send("GET", "/api/v1/catalog/articles/" + article + "/related", null);
    assertEquals(200, related.statusCode(), related.body());
    JsonNode relatedItems = json.readTree(related.body()).get("items");
    for (int i = 0; i < relatedItems.size(); i++)
      assertNotEquals(article, relatedItems.get(i).get("article").get("article_id").asString());

    assertEquals(422, client.send("GET", "/api/v1/recommendations/home?limit=0", null).statusCode());
    assertEquals(
        404, client.send("GET", "/api/v1/catalog/articles/missing/related", null).statusCode());
  }
}

package group3.presentation.http.catalog;

import group3.support.http.HttpTestSupport;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Catalog công khai và lỗi tham số phân trang qua HTTP. */
class CatalogHttpTests extends HttpTestSupport {
  @Test
  void anonymousUserCanReadProductAndVariants() throws Exception {
    String article = seedProduct();
    Client client = new Client();
    var response = client.send("GET", "/api/v1/catalog/articles/" + article, null);
    assertEquals(200, response.statusCode());
    var body = json.readTree(response.body());
    assertEquals(article, body.get("article_id").asString());
    assertEquals(1, body.get("skus").size());
    assertEquals("100000.00", body.get("price").get("amount").asString());
  }

  @Test
  void invalidPageSizeAndMissingArticleReturnStructuredErrors() throws Exception {
    Client client = new Client();
    assertEquals(422, client.send("GET", "/api/v1/catalog/articles?limit=51", null).statusCode());
    var response = client.send("GET", "/api/v1/catalog/articles/missing", null);
    assertEquals(404, response.statusCode());
    assertTrue(response.headers().firstValue("X-Request-Id").isPresent());
  }
}

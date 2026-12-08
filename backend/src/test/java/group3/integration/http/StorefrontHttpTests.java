package group3.integration.http;

import group3.support.http.HttpTestSupport;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StorefrontHttpTests extends HttpTestSupport {
  @Test
  void renderedProductFormUsesTheSameGuestCartAndCanBeReplayed() throws Exception {
    String article = seedProduct();
    URI base = URI.create("http://localhost:" + port);
    try (var browser = HttpClient.newBuilder()
        .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build()) {
      var page = browser.send(HttpRequest.newBuilder(base.resolve("/product?id=" + article)).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(200, page.statusCode(), page.body());
      assertFalse(page.body().contains("<script"));
      assertTrue(page.body().contains("Add to cart"));
      String form = "quantity=1&back=/cart";
      for (String field : new String[]{"sku", "existing", "revision", "key", "_csrf"}) {
        var match = Pattern.compile("name=\"" + field + "\" value=\"([^\"]*)\"").matcher(page.body());
        assertTrue(match.find(), "Missing product form field " + field);
        form += "&" + field + "=" + URLEncoder.encode(match.group(1), StandardCharsets.UTF_8);
      }
      var add = HttpRequest.newBuilder(base.resolve("/cart/item"))
          .header("Content-Type", "application/x-www-form-urlencoded")
          .POST(HttpRequest.BodyPublishers.ofString(form)).build();
      assertEquals(302, browser.send(add, HttpResponse.BodyHandlers.discarding()).statusCode());
      assertEquals(302, browser.send(add, HttpResponse.BodyHandlers.discarding()).statusCode());
      var cart = browser.send(HttpRequest.newBuilder(base.resolve("/api/v1/cart")).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(1, json.readTree(cart.body()).get("lines").get(0).get("quantity").asInt());
    }
  }
}

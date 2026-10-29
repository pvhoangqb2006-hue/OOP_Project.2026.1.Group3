package group3;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.account.Manager;
import group3.domain.account.User;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductChangeRequest;
import group3.shared.money.Money;
import java.net.*;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HttpIntegrationTests {
  @Value("${local.server.port}")
  int port;

  @Autowired UnitOfWork tx;
  @Autowired Repository<User> users;
  @Autowired Repository<Product> products;
  @Autowired Repository<Category> categories;
  @Autowired PasswordEncoder encoder;
  final ObjectMapper json = JsonMapper.builder().build();
  final String password = "test-password-123";

  class Client {
    final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
    String csrf;

    HttpResponse<String> send(String method, String path, Object body, Map<String, String> headers)
        throws Exception {
      var request =
          HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
              .header("Content-Type", "application/json");
      if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
      headers.forEach(request::header);
      request.method(
          method,
          body == null
              ? HttpRequest.BodyPublishers.noBody()
              : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
      return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> send(String method, String path, Object body) throws Exception {
      return send(method, path, body, Map.of());
    }

    void bootstrap() throws Exception {
      var response = send("POST", "/api/v1/session", Map.of());
      assertEquals(200, response.statusCode(), response.body());
      csrf = json.readTree(response.body()).get("csrf_token").asText();
    }

    void registerAndLogin() throws Exception {
      bootstrap();
      String email = UUID.randomUUID() + "@example.test";
      var registered =
          send(
              "POST",
              "/api/v1/auth/register",
              Map.of(
                  "email",
                  email,
                  "password",
                  password,
                  "full_name",
                  "Buyer",
                  "phone",
                  "0901000003"));
      assertEquals(201, registered.statusCode(), registered.body());
      assertFalse(registered.body().contains("password"));
      assertFalse(registered.body().contains("Hash"));
      String before =
          cookies.getCookieStore().getCookies().stream()
              .filter(c -> c.getName().equals("JSESSIONID"))
              .findFirst()
              .orElseThrow()
              .getValue();
      var logged = send("POST", "/api/v1/auth/login", Map.of("email", email, "password", password));
      assertEquals(200, logged.statusCode(), logged.body());
      csrf = json.readTree(logged.body()).get("csrf_token").asText();
      String after =
          cookies.getCookieStore().getCookies().stream()
              .filter(c -> c.getName().equals("JSESSIONID"))
              .findFirst()
              .orElseThrow()
              .getValue();
      assertNotEquals(before, after);
    }
  }

  String seedProduct() {
    return tx.write(
        () -> {
          Manager manager =
              new Manager(
                  UUID.randomUUID() + "@example.test",
                  encoder.encode(password),
                  "Manager",
                  "0901000001",
                  "Manager");
          users.insert(manager);
          Category category = new Category("HTTP category");
          categories.insert(category);
          Product product =
              new Product("HTTP Product", "Synthetic demo", "Demo", category, Money.of(100000));
          product.addVariant("M", "Black", 10);
          ProductChangeRequest.add(manager, product).approve(manager);
          products.insert(product);
          return product.getId();
        });
  }

  @Test
  void authenticationCsrfCheckoutOwnershipAndLogoutWorkOverHttp() throws Exception {
    String article = seedProduct();
    String sku = tx.read(() -> products.getById(article).getVariants().getFirst().getId());
    Client first = new Client();
    first.registerAndLogin();
    var current = first.send("GET", "/api/v1/cart", null);
    assertEquals(200, current.statusCode(), current.body());
    String revision = json.readTree(current.body()).get("revision").asText();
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
                quoted.get("revision").asText(),
                "quote_token",
                quoted.get("quote_token").asText(),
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
    assertEquals("DEMO", orderBody.get("mode").asText());
    assertEquals("CONFIRMED", orderBody.get("status").asText());
    assertTrue(order.headers().firstValue("X-Request-Id").isPresent());
    Client second = new Client();
    second.registerAndLogin();
    var forbidden =
        second.send("GET", "/api/v1/orders/" + orderBody.get("order_id").asText(), null);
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

  @Test
  void mutationWithoutCsrfAndCrossOriginBootstrapAreRejected() throws Exception {
    Client client = new Client();
    assertEquals(
        403,
        client
            .send(
                "POST",
                "/api/v1/auth/register",
                Map.of(
                    "email",
                    "x@example.test",
                    "password",
                    password,
                    "full_name",
                    "Buyer",
                    "phone",
                    "0901000003"))
            .statusCode());
    assertEquals(
        403,
        client
            .send(
                "POST", "/api/v1/session", Map.of(), Map.of("Origin", "https://untrusted.example"))
            .statusCode());
  }

  @Test
  void requestCannotOverrideIdentityAndDeletedAccountLosesAccess() throws Exception {
    Client client = new Client();
    client.registerAndLogin();
    var me = json.readTree(client.send("GET", "/api/v1/users/me", null).body());
    String id = me.get("user_id").asText();
    var malformed =
        client.send(
            "PATCH",
            "/api/v1/users/me",
            Map.of("full_name", "New", "phone", "0901000003", "user_id", "someone-else"));
    assertEquals(400, malformed.statusCode(), malformed.body());
    tx.run(
        () -> {
          User user = users.getById(id);
          user.delete();
          users.save(user);
        });
    assertEquals(403, client.send("GET", "/api/v1/cart", null).statusCode());
  }
}

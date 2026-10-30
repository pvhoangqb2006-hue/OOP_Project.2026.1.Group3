package group3.support.http;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.account.Manager;
import group3.domain.account.User;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductChangeRequest;
import group3.shared.money.Money;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

/** Server và HTTP client dùng chung; test ở các package con kế thừa và được đóng client sau mỗi bài. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"debug=false", "logging.level.root=WARN"})
public abstract class HttpTestSupport {
  private final List<Client> clients = new ArrayList<>();

  @org.junit.jupiter.api.AfterEach
  protected void closeHttpClients() {
    clients.forEach(client -> client.http.close());
    clients.clear();
  }

  @Value("${local.server.port}")
  protected int port;

  @Autowired protected UnitOfWork tx;
  @Autowired protected Repository<User> users;
  @Autowired protected Repository<Product> products;
  @Autowired protected Repository<Category> categories;
  @Autowired protected PasswordEncoder encoder;
  protected final ObjectMapper json = JsonMapper.builder().build();
  protected final String password = "test-password-123";

  protected class Client {
    final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
    String csrf;

    public Client() {
      clients.add(this);
    }

    public HttpResponse<String> send(String method, String path, Object body, Map<String, String> headers)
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

    public HttpResponse<String> send(String method, String path, Object body) throws Exception {
      return send(method, path, body, Map.of());
    }

    public void bootstrap() throws Exception {
      var response = send("POST", "/api/v1/session", Map.of());
      assertEquals(200, response.statusCode(), response.body());
      csrf = json.readTree(response.body()).get("csrf_token").asString();
    }

    public void registerAndLogin() throws Exception {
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
      csrf = json.readTree(logged.body()).get("csrf_token").asString();
      String after =
          cookies.getCookieStore().getCookies().stream()
              .filter(c -> c.getName().equals("JSESSIONID"))
              .findFirst()
              .orElseThrow()
              .getValue();
      assertNotEquals(before, after);
    }
  }

  protected String seedProduct() {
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

}

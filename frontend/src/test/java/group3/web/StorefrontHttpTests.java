package group3.web;

import group3.FashionStoreApplication;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.Product.ImportedVariant;
import group3.domain.tracking.EventType;
import group3.domain.tracking.InteractionEvent;
import group3.shared.money.Money;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
    classes = FashionStoreApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"logging.level.root=WARN"})
class StorefrontHttpTests {
  private static final Pattern CART_ITEM_FORM =
      Pattern.compile("<form\\b[^>]* action=\"/cart/item\"[^>]*>(.*?)</form>", Pattern.DOTALL);

  @Value("${local.server.port}") private int port;
  @Autowired private UnitOfWork tx;
  @Autowired private Repository<Category> categories;
  @Autowired private Repository<Product> products;
  @Autowired private Repository<InteractionEvent> events;
  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void renderedProductFormUsesTheSameGuestCartAndCanBeReplayed() throws Exception {
    String article = UUID.randomUUID().toString();
    seedProduct(article, List.of(new ImportedVariant(article + "-black", "M", "Black", 10)), List.of());
    URI base = URI.create("http://localhost:" + port);
    try (var browser = browser()) {
      var page = get(browser, base.resolve("/product?id=" + article));
      assertEquals(200, page.statusCode(), page.body());
      assertFalse(page.body().contains("<script"));
      assertTrue(page.body().contains("Add to cart"));
      String form = cartItemForm(page.body());
      assertEquals(302, submitCartItem(browser, base, form, 1, true).statusCode());
      assertEquals(302, submitCartItem(browser, base, form, 1, true).statusCode());
      var cart = get(browser, base.resolve("/api/v1/cart"));
      assertEquals(1, json.readTree(cart.body()).get("lines").get(0).get("quantity").asInt());
    }
  }

  @Test
  void selectedVariantAndGallerySurviveCartUpdatesFromBothPages() throws Exception {
    String article = UUID.randomUUID().toString();
    String selectedSku = article + "-white";
    String secondImage = "https://example.test/back.jpg";
    seedProduct(
        article,
        List.of(
            new ImportedVariant(article + "-black", "M", "Black", 10),
            new ImportedVariant(selectedSku, "L", "White", 3),
            new ImportedVariant(article + "-gray", "XL", "Gray", 0)),
        List.of("https://example.test/front.jpg", secondImage));

    URI base = URI.create("http://localhost:" + port);
    String detailPath = "/product?id=" + article + "&sku=" + selectedSku + "&photo=99";
    try (var browser = browser()) {
      var detail = get(browser, base.resolve(detailPath));
      assertEquals(200, detail.statusCode(), detail.body());
      var mainImage = Pattern.compile("<img\\b[^>]* src=\"([^\"]+)\"").matcher(detail.body());
      assertTrue(mainImage.find());
      assertEquals(secondImage, mainImage.group(1));
      assertTrue(detail.body().contains("<button disabled>XL · Gray</button>"));
      assertTrue(detail.body().contains("3 available in this variant"));
      String add = cartItemForm(detail.body());
      assertEquals(selectedSku, input(add, "sku"));
      assertEquals(detailPath, input(add, "back"));

      String stale = cartItemForm(get(browser, base.resolve(detailPath)).body());
      assertEquals(302, submitCartItem(browser, base, add, 2, true).statusCode());
      var staleResponse = submitCartItem(browser, base, stale, 1, true);
      assertEquals(400, staleResponse.statusCode(), staleResponse.body());
      assertTrue(staleResponse.body().contains("CART_REVISION_MISMATCH"));

      var refreshed = get(browser, base.resolve(detailPath));
      assertTrue(refreshed.body().contains("Cart (2)"));
      assertTrue(refreshed.body().contains("max=\"1\""));
      String addToExisting = cartItemForm(refreshed.body());
      assertEquals("2", input(addToExisting, "existing"));
      assertEquals(302, submitCartItem(browser, base, addToExisting, 1, true).statusCode());
      assertEquals(302, submitCartItem(browser, base, addToExisting, 1, true).statusCode());

      String cartForm = cartItemForm(get(browser, base.resolve("/cart")).body());
      assertEquals(selectedSku, input(cartForm, "sku"));
      var beforeEdit = json.readTree(get(browser, base.resolve("/api/v1/cart")).body()).get("lines");
      assertEquals(1, beforeEdit.size());
      assertEquals(3, beforeEdit.get(0).get("quantity").asInt());
      assertEquals(302, submitCartItem(browser, base, cartForm, 2, false).statusCode());
      var afterEdit = json.readTree(get(browser, base.resolve("/api/v1/cart")).body()).get("lines");
      assertEquals(2, afterEdit.get(0).get("quantity").asInt());
      String remove = cartItemForm(get(browser, base.resolve("/cart")).body());
      assertEquals(302, submitCartItem(browser, base, remove, 0, false).statusCode());
      assertTrue(json.readTree(get(browser, base.resolve("/api/v1/cart")).body()).get("lines").isEmpty());
    }
  }

  @Test
  void storefrontTracksClicksViewsFavoritesAndCartBeforeRedirectedRecommendations() throws Exception {
    String article = UUID.randomUUID().toString();
    seedProduct(article, List.of(new ImportedVariant(article + "-m", "M", "Black", 10)), List.of());
    URI base = URI.create("http://localhost:" + port);
    URI detail = base.resolve("/product?id=" + article + "&rec=");
    try (var browser = browser()) {
      var opened = get(browser, detail);
      assertEquals(200, opened.statusCode(), opened.body());
      assertEquals(List.of(EventType.CLICK, EventType.VIEW), interactionTypes(article));
      assertNull(tx.read(() -> events.findAll().stream().filter(event -> article.equals(event.getProductId())
          && event.getType() == EventType.VIEW).findFirst().orElseThrow().getDwellMillis()));

      var favorite = Pattern.compile("<form[^>]* action=\"/favorite\"[^>]*>(.*?)</form>", Pattern.DOTALL)
          .matcher(opened.body());
      assertTrue(favorite.find());
      var body = new StringJoiner("&");
      for (String field : List.of("id", "save", "back", "_csrf")) {
        body.add(field + "=" + URLEncoder.encode(input(favorite.group(1), field), StandardCharsets.UTF_8));
      }
      var saved = browser.send(HttpRequest.newBuilder(base.resolve("/favorite"))
          .header("Content-Type", "application/x-www-form-urlencoded")
          .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
      assertEquals(302, saved.statusCode(), saved.body());
      assertEquals(List.of(EventType.CLICK, EventType.VIEW, EventType.FAVORITE), interactionTypes(article));
      var refreshed = get(browser, detail);
      assertTrue(refreshed.body().contains("Saved in favorites"));
      assertEquals(302, submitCartItem(browser, base, cartItemForm(refreshed.body()), 1, true).statusCode());
      assertEquals(List.of(EventType.CLICK, EventType.VIEW, EventType.FAVORITE, EventType.ADD_TO_CART),
          interactionTypes(article));
      assertTrue(get(browser, detail).body().contains("Cart (1)"));
      assertEquals(4, interactionTypes(article).size(), "Same product redirects must not create extra visits");
      assertEquals(200, get(browser, base.resolve("/favorites")).statusCode());
      assertNotNull(tx.read(() -> events.findAll().stream().filter(event -> article.equals(event.getProductId())
          && event.getType() == EventType.VIEW).findFirst().orElseThrow().getDwellMillis()));
      assertEquals(4, interactionTypes(article).size(), "Finishing dwell must not count another view");
    }
  }

  private List<EventType> interactionTypes(String article) {
    return tx.read(() -> events.findAll().stream()
        .filter(event -> article.equals(event.getProductId()) && event.getType() != EventType.IMPRESSION)
        .map(InteractionEvent::getType).sorted().toList());
  }

  private void seedProduct(String article, List<ImportedVariant> variants, List<String> images) {
    tx.run(() -> {
      Category category = new Category("Storefront shirts");
      categories.insert(category);
      products.insert(Product.importActive(
          article, "Studio shirt", "Front and back", "Studio", category, Money.of(150000),
          variants, images));
    });
  }

  private static HttpClient browser() {
    return HttpClient.newBuilder()
        .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
        .build();
  }

  private static HttpResponse<String> get(HttpClient browser, URI uri) throws Exception {
    return browser.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
  }

  private static String cartItemForm(String page) {
    var match = CART_ITEM_FORM.matcher(page);
    assertTrue(match.find(), "Missing cart item form");
    return match.group(1);
  }

  private static String input(String form, String name) {
    var match = Pattern.compile("name=\"" + name + "\" value=\"([^\"]*)\"").matcher(form);
    assertTrue(match.find(), "Missing cart item field " + name);
    return HtmlUtils.htmlUnescape(match.group(1));
  }

  private static HttpResponse<String> submitCartItem(
      HttpClient browser, URI base, String form, int quantity, boolean addition) throws Exception {
    var body = new StringJoiner("&").add("quantity=" + quantity);
    for (String field : List.of("sku", "revision", "key", "back", "_csrf")) {
      body.add(field + "=" + URLEncoder.encode(input(form, field), StandardCharsets.UTF_8));
    }
    if (addition) {
      body.add("existing=" + URLEncoder.encode(input(form, "existing"), StandardCharsets.UTF_8));
    }
    var request = HttpRequest.newBuilder(base.resolve("/cart/item"))
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        .build();
    return browser.send(request, HttpResponse.BodyHandlers.ofString());
  }
}

package group3.web;

import static org.junit.jupiter.api.Assertions.*;

import group3.FashionStoreApplication;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.Product.ImportedVariant;
import group3.shared.money.Money;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
    classes = FashionStoreApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"logging.level.root=WARN"})
class StorefrontEditorialHttpTests {
  @Value("${local.server.port}") private int port;
  @Autowired private UnitOfWork tx;
  @Autowired private Repository<Category> categories;
  @Autowired private Repository<Product> products;

  @Test
  void editorialHomeMegaMenuDepartmentAndProductRecommendationRailsRenderWithoutScripts()
      throws Exception {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    String primaryId = "dress-a-" + suffix;
    String peerId = "dress-b-" + suffix;

    tx.run(() -> {
      Category ladiesCat = new Category("Ladies Dresses " + suffix);
      categories.insert(ladiesCat);
      products.insert(
          Product.importActive(
              primaryId,
              "Ribbed Knit Dress " + suffix,
              "Breathable everyday dress",
              "H&M",
              ladiesCat,
              Money.of(499000),
              List.of(new ImportedVariant(primaryId + "-m", "M", "Sand", 8)),
              List.of()));
      products.insert(
          Product.importActive(
              peerId,
              "Belted Linen Dress " + suffix,
              "Tailored midi dress",
              "H&M",
              ladiesCat,
              Money.of(549000),
              List.of(new ImportedVariant(peerId + "-m", "M", "Sand", 5)),
              List.of()));
    });

    URI base = URI.create("http://localhost:" + port);
    try (HttpClient client = HttpClient.newHttpClient()) {
      HttpResponse<String> home =
          client.send(HttpRequest.newBuilder(base.resolve("/")).build(), HttpResponse.BodyHandlers.ofString());
      assertEquals(200, home.statusCode(), home.body());
      String homeBody = home.body();
      assertFalse(homeBody.contains("<script"), "Templates must not emit script tags");
      assertTrue(homeBody.contains("class=\"mega-bar\""));
      assertTrue(homeBody.contains("Ladies"));
      assertTrue(homeBody.contains("Men"));
      assertTrue(homeBody.contains("Divided"));
      assertTrue(homeBody.contains("Kids &amp; Baby") || homeBody.contains("Kids & Baby"));
      assertTrue(homeBody.contains("Sport"));
      assertTrue(homeBody.contains("Sale"));
      assertTrue(homeBody.contains("Shop by Department"));
      assertTrue(homeBody.contains("Hot Hits"));
      assertTrue(homeBody.contains("New Collections"));
      assertTrue(homeBody.contains("Seasonal Sale Edit"));

      Matcher saleStrip =
          Pattern.compile("<div class=\"sale-strip\">(.*?)</div>\\s*<section", Pattern.DOTALL)
              .matcher(homeBody);
      assertTrue(saleStrip.find(), "Missing sale announcement strip");
      assertFalse(saleStrip.group(1).contains("%"));

      HttpResponse<String> ladies =
          client.send(
              HttpRequest.newBuilder(base.resolve("/shop?dept=LADIES")).build(),
              HttpResponse.BodyHandlers.ofString());
      assertEquals(200, ladies.statusCode(), ladies.body());
      assertFalse(ladies.body().contains("<script"));
      assertTrue(ladies.body().contains("LADIESWEAR"));
      assertTrue(ladies.body().contains("Quick sizes:"));

      HttpResponse<String> detail =
          client.send(
              HttpRequest.newBuilder(base.resolve("/product?id=" + primaryId)).build(),
              HttpResponse.BodyHandlers.ofString());
      assertEquals(200, detail.statusCode(), detail.body());
      String detailBody = detail.body();
      assertFalse(detailBody.contains("<script"));
      assertTrue(detailBody.contains("aria-label=\"Breadcrumb\""));
      assertTrue(detailBody.contains("More in Sand"));
      assertTrue(detailBody.contains("Most popular next purchases"));
      assertTrue(detailBody.contains("Similar style &amp; price"));
    }
  }
}

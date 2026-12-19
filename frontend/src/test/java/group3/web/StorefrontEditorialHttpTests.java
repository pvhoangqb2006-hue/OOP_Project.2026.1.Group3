package group3.web;

import static org.junit.jupiter.api.Assertions.*;

import group3.FashionStoreApplication;
import group3.application.port.persistence.CatalogMetadata.Classification;
import group3.application.port.persistence.CatalogMetadata;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product.ImportedVariant;
import group3.domain.catalog.Product;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@Import(StorefrontEditorialHttpTests.MetadataConfig.class)
@SpringBootTest(
    classes = FashionStoreApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"logging.level.root=WARN"})
class StorefrontEditorialHttpTests {
  @TestConfiguration
  static class MetadataConfig {
    @Bean
    CatalogMetadata metadata() {
      return ids -> ids.stream().collect(java.util.stream.Collectors.toMap(id -> id,
          id -> id.startsWith("other-")
              ? new Classification(id, "Baby/Children", "Kids", "Garment Full body", "Solid")
              : new Classification(id.replace("dress-c-", "dress-a-"), "Ladieswear", "Ladieswear", "Garment Full body",
                  id.startsWith("dress-a") ? "Stripe" : "Solid")));
    }
  }

  @Value("${local.server.port}") private int port;
  @Autowired private UnitOfWork tx;
  @Autowired private Repository<Category> categories;
  @Autowired private Repository<Product> products;

  @Test
  void editorialHomeFiltersAndProductRecommendationRailsRender()
      throws Exception {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    String primaryId = "dress-a-" + suffix;
    String peerId = "dress-b-" + suffix;
    String alternateId = "dress-c-" + suffix;

    String type = "hm-type-" + suffix;
    String otherId = "other-" + suffix;
    tx.run(() -> {
      Category ladiesCat = new Category(type, "Dress");
      categories.insert(ladiesCat);
      products.insert(Product.importActive(alternateId, "Ribbed Knit Dress (1) " + suffix,
          "", "H&M", ladiesCat, Money.of(399000),
          List.of(new ImportedVariant(alternateId + "-l", "L", "Black", 3),
              new ImportedVariant(alternateId + "-xl", "XL", "Black", 0)),
          List.of("https://example.test/black-front.jpg", "https://example.test/black-back.jpg")));
      products.insert(Product.importActive(otherId, "Kids Dress", "", "H&M", ladiesCat,
          Money.of(250000), List.of(new ImportedVariant(otherId + "-s", "S", "Pink", 1)), List.of()));
      products.insert(
          Product.importActive(
              primaryId,
              "Ribbed Knit Dress " + suffix,
              "Breathable everyday dress",
              "H&M",
              ladiesCat,
              Money.of(499000),
              List.of(new ImportedVariant(primaryId + "-m", "M", "Sand", 8)),
              List.of("https://example.test/sand-front.jpg", "https://example.test/sand-back.jpg")));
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
      assertTrue(homeBody.contains("<script src=\"/price-filter.js\" defer>"));
      assertTrue(homeBody.contains("class=\"mega-bar\""));
      String path = "/shop?dept=Ladieswear&index=Ladieswear&group=Garment%20Full%20body&category=" + type;
      assertTrue(homeBody.contains(path.replace("&", "&amp;")));
      assertTrue(homeBody.contains("Baby%2FChildren"));
      assertTrue(homeBody.contains(">Ladies</a>"));
      assertTrue(homeBody.contains(">Kids &amp; Baby</a>"));
      assertFalse(homeBody.contains("dept=SALE"));
      assertFalse(homeBody.contains("q=Ladies"));
      assertTrue(homeBody.contains("/product?id=" + primaryId));
      assertFalse(homeBody.contains("/product?id=" + alternateId));
      assertTrue(homeBody.contains("Shop by Department"));
      assertTrue(homeBody.contains("Hot Hits"));
      assertTrue(homeBody.contains("New Collections"));
      assertTrue(homeBody.contains("Seasonal Sale Edit"));
      assertFalse(homeBody.contains("Inspired by your activity"));

      Matcher saleStrip =
          Pattern.compile("<div class=\"sale-strip\">(.*?)</div>\\s*<section", Pattern.DOTALL)
              .matcher(homeBody);
      assertTrue(saleStrip.find(), "Missing sale announcement strip");
      assertFalse(saleStrip.group(1).contains("%"));

      HttpResponse<String> ladies =
          client.send(
              HttpRequest.newBuilder(base.resolve(path)).build(),
              HttpResponse.BodyHandlers.ofString());
      assertEquals(200, ladies.statusCode(), ladies.body());
      assertTrue(ladies.body().contains("aria-current=\"true\">Ladies</a>"));
      assertTrue(ladies.body().contains("<script src=\"/price-filter.js\" defer>"));
      String filterForm = ladies.body().split("<form class=\"filters\"", 2)[1].split("</form>", 2)[0];
      assertTrue(filterForm.contains("name=\"dept\" value=\"Ladieswear\""));
      assertTrue(filterForm.contains("name=\"index\" value=\"Ladieswear\""));
      assertTrue(filterForm.contains("name=\"group\" value=\"Garment Full body\""));
      assertTrue(filterForm.contains("value=\"" + type + "\" selected"));
      assertFalse(filterForm.contains("name=\"brand\""));
      assertFalse(filterForm.contains("<legend>Price"));
      assertTrue(filterForm.contains("data-price-min"));
      assertTrue(filterForm.contains("data-price-max"));
      assertTrue(filterForm.contains("max=\"549000\""));
      var sliderScript = client.send(HttpRequest.newBuilder(base.resolve("/price-filter.js")).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(200, sliderScript.statusCode());
      assertTrue(sliderScript.body().contains("data-price-filter"));

      var priced = client.send(HttpRequest.newBuilder(base.resolve(
          path + "&min_price=400000&max_price=520000")).build(), HttpResponse.BodyHandlers.ofString());
      assertEquals(200, priced.statusCode());
      assertTrue(priced.body().contains("value=\"400000\""));
      assertTrue(priced.body().contains("value=\"520000\""));
      assertTrue(priced.body().contains("max=\"549000\""));
      assertTrue(priced.body().contains("/product?id=" + primaryId));
      assertFalse(priced.body().contains("/product?id=" + peerId));
      assertFalse(priced.body().contains("/product?id=" + alternateId));

      assertTrue(ladies.body().contains("2 products"));
      assertTrue(ladies.body().contains("/product?id=" + primaryId));
      assertTrue(ladies.body().contains("/product?id=" + peerId));
      assertFalse(ladies.body().contains("/product?id=" + otherId));
      assertFalse(ladies.body().contains("/product?id=" + alternateId));
      var black = client.send(HttpRequest.newBuilder(base.resolve(path + "&color=Black&size=L")).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(200, black.statusCode());
      assertTrue(black.body().contains("1 product"));
      assertTrue(black.body().contains("/product?id=" + alternateId));
      assertFalse(black.body().contains("/product?id=" + primaryId));
      assertFalse(ladies.body().contains("Picked for you"));

      var filtered = client.send(HttpRequest.newBuilder(base.resolve(
          path + "&pattern=Stripe&color=Sand&size=M&sort=PRICE_ASC")).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(200, filtered.statusCode());
      assertTrue(filtered.body().contains("Stripe · Sand"));
      assertTrue(filtered.body().contains("/product?id=" + primaryId));
      assertFalse(filtered.body().contains("/product?id=" + peerId));

      var api = client.send(HttpRequest.newBuilder(base.resolve(
          "/api/v1/catalog/articles?dept=Baby%2FChildren&category=" + type)).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(200, api.statusCode());
      assertTrue(api.body().contains(otherId));
      assertFalse(api.body().contains(primaryId));

      HttpResponse<String> detail =
          client.send(
              HttpRequest.newBuilder(base.resolve("/product?id=" + primaryId)).build(),
              HttpResponse.BodyHandlers.ofString());
      assertEquals(200, detail.statusCode(), detail.body());
      String detailBody = detail.body();
      assertFalse(detailBody.contains("<script"));
      assertTrue(detailBody.contains("aria-label=\"Breadcrumb\""));
      String colorOptions = detailBody.split("class=\"row color-options\"", 2)[1].split("</div>", 2)[0];
      assertTrue(colorOptions.contains("Sand"));
      assertTrue(colorOptions.contains("Black"));
      assertFalse(colorOptions.contains("/product?id=" + peerId));
      assertFalse(colorOptions.contains("/product?id=" + otherId));
      assertTrue(colorOptions.contains("aria-current=\"true\""));
      assertFalse(colorOptions.contains("href=\"\""));
      assertTrue(colorOptions.contains("https://example.test/black-front.jpg"));
      var colorLink = Pattern.compile("href=\"(/product\\?id=" + alternateId + "[^\"]*)\"")
          .matcher(colorOptions);
      assertTrue(colorLink.find());
      String alternatePath = org.springframework.web.util.HtmlUtils.htmlUnescape(colorLink.group(1));
      assertTrue(alternatePath.contains("size=M"));
      assertFalse(alternatePath.contains("rec="));
      var blackDetail = client.send(HttpRequest.newBuilder(base.resolve(alternatePath)).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(200, blackDetail.statusCode(), blackDetail.body());
      String alternateBody = blackDetail.body();
      var mainImage = Pattern.compile("<img\\b[^>]* src=\"([^\"]+)\"").matcher(alternateBody);
      assertTrue(mainImage.find());
      assertEquals("https://example.test/black-front.jpg", mainImage.group(1));
      assertTrue(alternateBody.contains("https://example.test/black-back.jpg"));
      assertTrue(alternateBody.contains("value=\"" + alternateId + "-l\""));
      assertTrue(alternateBody.contains("<button disabled>XL</button>"));
      assertFalse(alternateBody.contains("sku=" + primaryId + "-m"));
      assertTrue(alternateBody.contains("3 available in this variant"));
      assertTrue(alternateBody.contains("399.000"));
      assertFalse(detailBody.substring(detailBody.indexOf("</div>", detailBody.indexOf("class=\"row color-options\"")))
          .contains("/product?id=" + alternateId));
      assertTrue(detailBody.contains("You may also like"));
      assertFalse(detailBody.contains("More in Sand"));
      assertFalse(detailBody.contains("Most popular next purchases"));
      assertFalse(detailBody.contains("Similar style &amp; price"));

      tx.run(() -> {
        Category extra = new Category("Editorial test collection");
        categories.insert(extra);
        for (int i = 0; i < 35; i++) {
          String id = "rail-" + suffix + "-" + i;
          products.insert(Product.importActive(id, "Collection item " + i, "", "H&M", extra,
              Money.of(100000 + 1000 * i),
              List.of(new ImportedVariant(id + "-m", "M", "Black", 3)), List.of()));
        }
      });
      var fullHome = client.send(HttpRequest.newBuilder(base.resolve("/")).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(200, fullHome.statusCode(), fullHome.body());
      var rows = Pattern.compile("<div[^>]*class=\"grid compact\\s+home-rail-products\"[^>]*>(.*?)</section>",
          Pattern.DOTALL).matcher(fullHome.body());
      int sections = 0;
      while (rows.find()) {
        assertEquals(30, Pattern.compile("<article class=\"product\"").matcher(rows.group(1)).results().count());
        sections++;
      }
      assertEquals(4, sections);
      String collection = fullHome.body().split("id=\"products\"", 2)[1];
      assertEquals(30, Pattern.compile("<article class=\"product\"").matcher(collection).results().count());
      assertTrue(collection.contains("Next page"));
      var fullDetail = client.send(HttpRequest.newBuilder(base.resolve("/product?id=" + primaryId)).build(),
          HttpResponse.BodyHandlers.ofString());
      assertEquals(200, fullDetail.statusCode(), fullDetail.body());
      var related = Pattern.compile("<div[^>]*class=\"grid compact\\s+home-rail-products\"[^>]*>(.*?)</section>",
          Pattern.DOTALL).matcher(fullDetail.body());
      assertTrue(related.find());
      assertEquals(30, Pattern.compile("<article class=\"product\"").matcher(related.group(1)).results().count());
      assertFalse(related.group(1).contains("href=\"/product?id=" + primaryId));
      assertFalse(related.group(1).contains("href=\"/product?id=" + alternateId));
      assertFalse(related.find());
      assertFalse(fullHome.body().contains("Inspired by your activity"));
      assertTrue(fullHome.body().contains(">Editorial test collection</a>"));
      assertFalse(fullHome.body().contains(">Categories</a>"));
      assertFalse(fullHome.body().contains("/product?id=" + alternateId));
    }
  }
}

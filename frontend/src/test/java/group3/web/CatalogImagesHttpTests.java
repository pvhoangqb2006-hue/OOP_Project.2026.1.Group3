package group3.web;

import static org.junit.jupiter.api.Assertions.*;

import group3.FashionStoreApplication;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.shared.money.Money;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(classes = FashionStoreApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"logging.level.root=WARN", "fashion.catalog.image-base-url=http://127.0.0.1:8000"})
class CatalogImagesHttpTests {
  @TempDir static Path images;
  @Value("${local.server.port}") private int port;
  @Autowired private UnitOfWork tx;
  @Autowired private Repository<Category> categories;
  @Autowired private Repository<Product> products;

  @DynamicPropertySource
  static void configureImages(DynamicPropertyRegistry properties) {
    properties.add("fashion.catalog.image-directory", () -> images.toString());
  }

  @Test
  void remoteVisitorsGetSameOriginImagesAndCachedThumbnails() throws Exception {
    String id = "0108775015";
    String local = "http://127.0.0.1:8000/images/010/" + id + ".jpg";
    String external = "https://cdn.example.test/images/010/" + id + ".jpg";
    String full = "/api/v1/catalog/images/" + id + ".jpg";
    String preview = full + "?thumbnail=true";
    Path file = Files.createDirectories(images.resolve("010")).resolve(id + ".jpg");
    ImageIO.write(new BufferedImage(800, 1200, BufferedImage.TYPE_INT_RGB), "JPEG", file.toFile());
    tx.run(() -> {
      var category = new Category("Shirts");
      categories.insert(category);
      products.insert(Product.importActive(id, "Shirt", "", "H&M", category, Money.of(100000),
          List.of(new Product.ImportedVariant("shirt-m", "M", "Black", 3)), List.of(local, external)));
    });

    URI base = URI.create("http://localhost:" + port);
    try (var client = HttpClient.newHttpClient()) {
      for (String path : List.of("/shop", "/product?id=" + id, "/api/v1/catalog/articles",
          "/api/v1/catalog/articles/" + id, "/api/v1/recommendations/home")) {
        var response = client.send(HttpRequest.newBuilder(base.resolve(path)).build(), BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), path);
        assertFalse(response.body().contains("127.0.0.1"), path);
        assertTrue(response.body().contains(path.equals("/shop") ? preview : full), path);
        if (path.startsWith("/product") || path.endsWith("/" + id)) {
          assertTrue(response.body().contains(external), path);
        }
      }
      var original = client.send(HttpRequest.newBuilder(base.resolve(full)).build(), BodyHandlers.ofByteArray());
      assertArrayEquals(Files.readAllBytes(file), original.body());
      var request = HttpRequest.newBuilder(base.resolve(preview));
      var card = client.send(request.build(), BodyHandlers.ofByteArray());
      assertEquals(200, card.statusCode());
      assertEquals("image/jpeg", card.headers().firstValue("content-type").orElseThrow());
      assertTrue(card.headers().firstValue("cache-control").orElseThrow().contains("public"));
      assertTrue(card.headers().firstValue("set-cookie").isEmpty());
      var image = ImageIO.read(new ByteArrayInputStream(card.body()));
      assertEquals(400, image.getWidth());
      assertEquals(600, image.getHeight());
      request.header("If-Modified-Since", card.headers().firstValue("last-modified").orElseThrow());
      assertEquals(304, client.send(request.build(), BodyHandlers.discarding()).statusCode());
      for (String bad : List.of("missing", "0000000000", "0108775015.txt")) {
        var url = base.resolve("/api/v1/catalog/images/" + bad + ".jpg");
        assertEquals(404, client.send(HttpRequest.newBuilder(url).build(), BodyHandlers.discarding()).statusCode());
      }
    }
  }
}

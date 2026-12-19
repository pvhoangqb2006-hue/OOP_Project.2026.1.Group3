package group3.configuration.demo;

import static org.junit.jupiter.api.Assertions.*;

import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.infrastructure.persistence.memory.InMemoryRepository;
import group3.infrastructure.persistence.memory.InMemoryUnitOfWork;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DemoDatasetTest {
  @TempDir Path directory;

  @Test
  void importsActualArticlesImagesAndSalesWhileKeepingColorFamilies() throws Exception {
    String header = "article_id,product_code,prod_name,product_type_no,product_type_name,"
        + "product_group_name,graphical_appearance_name,colour_group_name,index_group_name,index_name,detail_desc";
    Files.writeString(directory.resolve("articles_kcore.csv"), header + "\n"
        + "0108775015,108775,Strap top,49,Top,Garment Upper body,Solid,White,Ladieswear,Ladieswear,\"A top, with straps\"\n"
        + "0108775044,108775,Strap top,49,Top,Garment Upper body,Solid,Black,Ladieswear,Ladieswear,Second color\n");
    Files.writeString(directory.resolve("transactions_kcore.csv"), "t_dat,customer_id,article_id\n"
        + "2020-09-22,anonymous,0108775015\n2020-09-22,anonymous,0108775044\n2020-09-22,anonymous,0108775044\n");
    Path images = Files.createDirectories(directory.resolve("images/Ladieswear/Tops"));
    Files.write(images.resolve("0108775015.jpg"), new byte[]{1});
    Files.write(images.resolve("0108775044.jpg"), new byte[]{2});
    var tx = new InMemoryUnitOfWork();
    var products = new InMemoryRepository<Product>(tx, "products");
    var categories = new InMemoryRepository<Category>(tx, "categories");
    var dataset = new DemoDataset(directory.toString(), 8082, tx, products, categories);
    dataset.run(null);
    var metadata = dataset.load(List.of("0108775015", "0108775044", "unrelated"));
    assertEquals(2, metadata.size());
    assertEquals("0108775", metadata.get("0108775015").productCode());
    assertEquals(metadata.get("0108775015"), metadata.get("0108775044"));
    tx.read(() -> {
      Product white = products.getById("0108775015");
      Product black = products.getById("0108775044");
      assertEquals("A top, with straps", white.getDescription());
      assertEquals(1, white.getSoldCount());
      assertEquals(2, black.getSoldCount());
      assertEquals(white.getPrice(), black.getPrice());
      assertTrue(black.getVariants().stream().allMatch(variant -> variant.getColor().equals("Black")));
      assertEquals("http://127.0.0.1:8082/demo-images/0108775044.jpg", black.getMainImage());
      return null;
    });
    assertEquals("/demo-images/0108775044.jpg",
        dataset.browserImage("http://127.0.0.1:8082/demo-images/0108775044.jpg"));
    assertEquals(images.resolve("0108775044.jpg").toRealPath(), dataset.image("0108775044").orElseThrow());
    assertTrue(dataset.image("../articles_kcore").isEmpty());
    assertEquals(List.of("one", "two, three", "He said \"Hi\""), DemoDataset.parseCsv("one,\"two, three\",\"He said \"\"Hi\"\"\""));
  }
}

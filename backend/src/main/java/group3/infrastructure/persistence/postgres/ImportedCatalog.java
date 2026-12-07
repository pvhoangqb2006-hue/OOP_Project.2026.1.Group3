package group3.infrastructure.persistence.postgres;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.shared.money.Money;
import java.math.BigDecimal;
import java.net.URI;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Copies a selected set of sellable source articles into the backend catalog. */
@Component
@Profile("postgres")
@ConditionalOnProperty(name = "fashion.catalog.import-limit")
public final class ImportedCatalog implements ApplicationRunner {
  private static final String QUERY = """
      WITH selected AS (
        SELECT p.* FROM public.products p
        WHERE p.status = 'ACTIVE' AND EXISTS (
          SELECT 1 FROM public.product_variants v
          WHERE v.product_id = p.id AND v.is_active AND v.currency_code = 'VND'
            AND v.selling_price > 0
        )
        ORDER BY p.article_id LIMIT ?
      )
      SELECT p.article_id, p.name, p.description, t.source_code, t.name AS category,
             c.name AS colour, s.code AS size, v.sku, v.stock_quantity, v.selling_price,
             ARRAY(SELECT image_path FROM public.product_images i
                   WHERE i.product_id = p.id ORDER BY i.display_order) AS images
      FROM selected p
      JOIN public.product_types t ON t.id = p.product_type_id
      JOIN public.colours c ON c.id = p.colour_id
      JOIN public.product_variants v ON v.product_id = p.id
      JOIN public.sizes s ON s.id = v.size_id
      WHERE v.is_active AND v.currency_code = 'VND' AND v.selling_price > 0
      ORDER BY p.article_id, v.id
      """;

  private record Article(String id, String name, String description, String categoryId,
      String category, BigDecimal price, String[] images, List<Product.ImportedVariant> variants) {}

  private final UnitOfWork tx;
  private final Repository<Product> products;
  private final Repository<Category> categories;
  private final String url;
  private final String user;
  private final String password;
  private final int limit;
  private final URI imageBase;

  public ImportedCatalog(UnitOfWork tx, Repository<Product> products, Repository<Category> categories,
      @Value("${DB_URL}") String url, @Value("${DB_USER}") String user,
      @Value("${DB_PASSWORD:}") String password,
      @Value("${fashion.catalog.import-limit}") int limit,
      @Value("${fashion.catalog.image-base-url:}") String imageBase) {
    this.tx = tx;
    this.products = products;
    this.categories = categories;
    this.url = url;
    this.user = user;
    this.password = password;
    if (limit < 1) throw new IllegalArgumentException("Catalog import limit must be positive");
    this.limit = limit;
    this.imageBase = imageBase.isBlank() ? null
        : URI.create(imageBase.endsWith("/") ? imageBase : imageBase + "/");
    if (this.imageBase != null && (this.imageBase.getHost() == null
        || !List.of("http", "https").contains(this.imageBase.getScheme()))) {
      throw new IllegalArgumentException("Catalog image base URL must be an HTTP(S) URL");
    }
  }

  @Override
  public void run(ApplicationArguments arguments) throws SQLException {
    var articles = readSource();
    tx.run(() -> {
      for (Article article : articles) {
        if (products.findById(article.id()).isPresent()) continue;
        var category = categories.findById(article.categoryId()).orElseGet(() -> {
          var created = new Category(article.categoryId(), article.category());
          categories.insert(created);
          return created;
        });
        List<String> images = imageBase == null ? List.of()
            : java.util.Arrays.stream(article.images())
                .map(path -> imageBase.resolve(path).toString()).toList();
        products.insert(Product.importActive(article.id(), article.name(), article.description(),
            "H&M", category, new Money(article.price(), "VND"), article.variants(), images));
      }
    });
  }

  private List<Article> readSource() throws SQLException {
    var articles = new LinkedHashMap<String, Article>();
    try (var connection = DriverManager.getConnection(url, user, password);
        var query = connection.prepareStatement(QUERY)) {
      query.setInt(1, limit);
      try (var rows = query.executeQuery()) {
        while (rows.next()) {
          String id = rows.getString("article_id");
          BigDecimal price = rows.getBigDecimal("selling_price");
          Article article = articles.get(id);
          if (article == null) {
            var images = rows.getArray("images");
            try {
              article = new Article(id, rows.getString("name"), rows.getString("description"),
                  "hm-type-" + rows.getInt("source_code"), rows.getString("category"), price,
                  (String[]) images.getArray(), new ArrayList<>());
              articles.put(id, article);
            } finally {
              images.free();
            }
          }
          if (article.price().compareTo(price) != 0) {
            throw new IllegalStateException("Article " + id + " has multiple active variant prices");
          }
          article.variants().add(new Product.ImportedVariant(rows.getString("sku"),
              rows.getString("size"), rows.getString("colour"), rows.getInt("stock_quantity")));
        }
      }
    }
    return List.copyOf(articles.values());
  }
}

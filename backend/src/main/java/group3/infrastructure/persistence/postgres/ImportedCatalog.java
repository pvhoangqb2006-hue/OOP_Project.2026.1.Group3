package group3.infrastructure.persistence.postgres;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.shared.money.Money;
import java.math.BigDecimal;
import java.net.URI;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Copies a selected set of sellable source articles into the backend catalog. */
@Component
@Profile("postgres")
public final class ImportedCatalog implements ApplicationRunner {
  private static final String QUERY = """
      WITH initial_articles AS (
        SELECT p.product_code FROM public.products p
        WHERE p.status = 'ACTIVE' AND EXISTS (
          SELECT 1 FROM public.product_variants v
          WHERE v.product_id = p.id AND v.is_active AND v.currency_code = 'VND'
            AND v.selling_price > 0
        )
        ORDER BY p.article_id LIMIT ?
      ), initial_codes AS (
        SELECT DISTINCT product_code FROM initial_articles
      ), families AS (
        SELECT product_code FROM initial_codes
        UNION
        SELECT product_code FROM public.products
        WHERE article_id = ANY (?) AND status = 'ACTIVE'
      ), selected AS (
        SELECT p.* FROM public.products p
        JOIN families f ON f.product_code = p.product_code
        WHERE p.status = 'ACTIVE'
          AND (p.product_code IN (SELECT product_code FROM initial_codes)
               OR NOT (p.article_id = ANY (?)))
      )
      SELECT p.article_id, p.name, p.description, t.source_code, t.name AS category,
             c.name AS colour, s.code AS size, v.sku, v.stock_quantity, v.selling_price,
             ARRAY(SELECT image_path FROM public.product_images i
                   WHERE i.product_id = p.id ORDER BY i.display_order, i.id) AS images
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
  private final DataSource dataSource;
  private final int limit;
  private final URI imageBase;

  public ImportedCatalog(UnitOfWork tx, Repository<Product> products, Repository<Category> categories,
      DataSource dataSource,
      @Value("${fashion.catalog.import-limit:0}") int limit,
      @Value("${fashion.catalog.image-base-url:}") String imageBase) {
    this.tx = tx;
    this.products = products;
    this.categories = categories;
    this.dataSource = dataSource;
    if (limit < 0) throw new IllegalArgumentException("Catalog import limit must be nonnegative");
    this.limit = limit;
    String base = imageBase.strip();
    this.imageBase = base.isEmpty() ? null : URI.create(base.endsWith("/") ? base : base + "/");
    if (this.imageBase != null && (!isWebImage(this.imageBase)
        || this.imageBase.getRawQuery() != null || this.imageBase.getRawFragment() != null)) {
      throw new IllegalArgumentException("Catalog image base URL must be an HTTP(S) URL");
    }
  }

  @Override
  public void run(ApplicationArguments arguments) throws SQLException {
    // Complete existing imported families even when new catalog importing is disabled.
    List<String> existingArticles = tx.catalogRead(() -> products.findAll().stream()
        .filter(Product::isOnSale)
        .filter(product -> product.getCategory().getId().startsWith("hm-type-"))
        .map(Product::getId).toList());
    if (limit == 0 && existingArticles.isEmpty()) return;
    var articles = readSource(existingArticles);
    if (articles.isEmpty()) return;
    tx.run(() -> {
      for (Article article : articles) {
        var existing = products.findById(article.id());
        if (existing.isPresent()) {
          Product product = existing.get();
          if (!product.getImages().isEmpty()) continue;
          var images = resolveImages(article.images(), imageBase);
          if (images.isEmpty()) continue;
          images.forEach(product::addImage);
          products.save(product);
          continue;
        }
        var category = categories.findById(article.categoryId()).orElseGet(() -> {
          var created = new Category(article.categoryId(), article.category());
          categories.insert(created);
          return created;
        });
        products.insert(Product.importActive(article.id(), article.name(), article.description(),
            "H&M", category, new Money(article.price(), "VND"), article.variants(),
            resolveImages(article.images(), imageBase)));
      }
    });
  }

  static List<String> resolveImages(String[] paths, URI base) {
    var urls = new LinkedHashSet<String>();
    for (String path : paths) {
      // Parse each row independently so a bad image reference cannot block catalog startup.
      URI image;
      try {
        image = URI.create(path.strip());
      } catch (IllegalArgumentException malformed) {
        continue;
      }
      if (!image.isAbsolute() && base != null && image.getRawAuthority() == null
          && image.getRawPath() != null && !image.getRawPath().isBlank()) {
        image = base.resolve(image);
      }
      if (isWebImage(image)) {
        String url = image.toASCIIString();
        int schemeLength = image.getScheme().length();
        urls.add(url.substring(0, schemeLength).toLowerCase(Locale.ROOT) + url.substring(schemeLength));
      }
    }
    return List.copyOf(urls);
  }

  private static boolean isWebImage(URI uri) {
    return uri.getHost() != null && uri.getRawUserInfo() == null
        && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
  }

  private List<Article> readSource(List<String> existingArticles) throws SQLException {
    var articles = new LinkedHashMap<String, Article>();
    try (var connection = dataSource.getConnection();
        var query = connection.prepareStatement(QUERY)) {
      query.setInt(1, limit);
      var existingIds = connection.createArrayOf("varchar", existingArticles.toArray());
      try {
        query.setArray(2, existingIds);
        query.setArray(3, existingIds);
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
      } finally {
        existingIds.free();
      }
    }
    return List.copyOf(articles.values());
  }
}

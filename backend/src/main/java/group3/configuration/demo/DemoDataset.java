package group3.configuration.demo;

import group3.application.port.persistence.CatalogMetadata;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.shared.money.Money;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Loads the local H&M demo files into the ordinary in-memory catalog and metadata adapter. */
@Component
@Profile("demo & !postgres")
@ConditionalOnProperty(name = "fashion.demo.dataset")
public final class DemoDataset implements ApplicationRunner, CatalogMetadata {
  private static final List<String> APPAREL = List.of("XS", "S", "M", "L", "XL", "XXL");
  private static final List<String> BABY = List.of("56", "62", "68", "74", "80", "86", "92", "98");
  private static final List<String> CHILD = List.of("92", "98", "104", "110", "116", "122", "128", "134", "140");
  private static final List<String> YOUTH = List.of("134", "140", "146", "152", "158", "164", "170");
  private final Path root;
  private final String imageBase;
  private final UnitOfWork tx;
  private final Repository<Product> products;
  private final Repository<Category> categories;
  private volatile Map<String, Classification> classifications = Map.of();
  private volatile Map<String, Path> images = Map.of();

  public DemoDataset(@Value("${fashion.demo.dataset}") String directory,
      @Value("${server.port:8080}") int port, UnitOfWork tx,
      Repository<Product> products, Repository<Category> categories) {
    this.root = Path.of(directory).toAbsolutePath().normalize();
    this.imageBase = "http://127.0.0.1:" + port + "/demo-images/";
    this.tx = tx;
    this.products = products;
    this.categories = categories;
  }

  private record Article(String id, String name, String description, String categoryId, String category,
      String color, Classification metadata) {}

  @Override
  public void run(ApplicationArguments args) throws IOException {
    Map<String, Article> articles = readArticles();
    Map<String, Path> imageFiles = indexImages(articles);
    Map<String, Integer> sales = readSales(articles);
    // Publish metadata before the single atomic catalog import becomes visible to requests.
    var metadata = new HashMap<String, Classification>();
    articles.values().forEach(article -> metadata.put(article.id(), article.metadata()));
    classifications = Map.copyOf(metadata);
    images = Map.copyOf(imageFiles);
    tx.run(() -> {
      for (Article article : articles.values()) {
        Category category = categories.findById(article.categoryId()).orElseGet(() -> {
          var created = new Category(article.categoryId(), article.category());
          categories.insert(created);
          return created;
        });
        List<Product.ImportedVariant> variants = variants(article);
        Product product = Product.importActive(article.id(), article.name(), article.description(),
            "H&M", category, Money.of(price(article)), variants,
            List.of(imageBase + article.id() + ".jpg"));
        product.recordSale(sales.getOrDefault(article.id(), 0));
        products.insert(product);
      }
    });
    long families = metadata.values().stream().map(Classification::productCode).distinct().count();
    long transactions = sales.values().stream().mapToLong(Integer::longValue).sum();
    System.out.printf(Locale.ROOT, "Demo dataset: %d articles, %d product codes, %d images, %d historical transactions.%n",
        articles.size(), families, images.size(), transactions);
  }

  @Override
  public Map<String, Classification> load(List<String> articleIds) {
    var result = new HashMap<String, Classification>();
    for (String id : articleIds) {
      var entry = classifications.get(id);
      if (entry != null) result.put(id, entry);
    }
    return result;
  }

  public Optional<Path> image(String articleId) {
    return Optional.ofNullable(images.get(articleId));
  }

  /** Render the local image via the current web origin, including when demo is shared over LAN. */
  public String browserImage(String url) {
    return url != null && url.startsWith(imageBase) ? "/demo-images/" + url.substring(imageBase.length()) : url;
  }

  private Map<String, Article> readArticles() throws IOException {
    var articles = new LinkedHashMap<String, Article>();
    try (var reader = Files.newBufferedReader(root.resolve("articles_kcore.csv"), StandardCharsets.UTF_8)) {
      var header = header(reader);
      String line;
      while ((line = reader.readLine()) != null) {
        List<String> row = parseCsv(line);
        String id = field(row, header, "article_id");
        if (!id.matches("[0-9]{10}")) throw new IOException("Invalid demo article_id: " + id);
        String code = field(row, header, "product_code");
        if (!code.matches("[0-9]{1,7}")) throw new IOException("Invalid demo product_code for " + id);
        code = "0".repeat(7 - code.length()) + code;
        var classification = new Classification(code, field(row, header, "index_group_name"),
            field(row, header, "index_name"), field(row, header, "product_group_name"),
            field(row, header, "graphical_appearance_name"));
        var article = new Article(id, field(row, header, "prod_name"), field(row, header, "detail_desc"),
            "hm-type-" + Integer.parseInt(field(row, header, "product_type_no")),
            field(row, header, "product_type_name"), field(row, header, "colour_group_name"), classification);
        if (articles.putIfAbsent(id, article) != null) throw new IOException("Duplicate demo article: " + id);
      }
    }
    if (articles.isEmpty()) throw new IOException("Demo catalog is empty");
    return articles;
  }

  private Map<String, Path> indexImages(Map<String, Article> articles) throws IOException {
    var result = new HashMap<String, Path>();
    Path imageRoot = root.resolve("images").toRealPath();
    try (var files = Files.walk(imageRoot)) {
      for (Path path : files.filter(Files::isRegularFile).toList()) {
        String filename = path.getFileName().toString();
        if (!filename.matches("[0-9]{10}\\.jpg")) continue;
        String id = filename.substring(0, 10);
        if (!articles.containsKey(id)) continue;
        Path real = path.toRealPath();
        if (!real.startsWith(imageRoot)) throw new IOException("Image outside demo image directory: " + id);
        if (result.putIfAbsent(id, real) != null) throw new IOException("Duplicate demo image: " + id);
      }
    }
    if (result.size() != articles.size())
      throw new IOException("Missing images for " + (articles.size() - result.size()) + " demo articles");
    return result;
  }

  private Map<String, Integer> readSales(Map<String, Article> articles) throws IOException {
    var counts = new HashMap<String, Integer>();
    try (var reader = Files.newBufferedReader(root.resolve("transactions_kcore.csv"), StandardCharsets.UTF_8)) {
      var header = header(reader);
      String line;
      while ((line = reader.readLine()) != null) {
        String id = field(parseCsv(line), header, "article_id");
        if (!articles.containsKey(id)) throw new IOException("Transaction for unknown demo article: " + id);
        counts.merge(id, 1, Integer::sum);
      }
    }
    return counts;
  }

  private static Map<String, Integer> header(BufferedReader reader) throws IOException {
    String line = reader.readLine();
    if (line == null) throw new IOException("Empty demo CSV");
    List<String> columns = parseCsv(line.replaceFirst("^\\uFEFF", ""));
    var result = new HashMap<String, Integer>();
    for (int i = 0; i < columns.size(); i++) result.put(columns.get(i), i);
    return result;
  }

  private static String field(List<String> row, Map<String, Integer> header, String name) throws IOException {
    Integer index = header.get(name);
    if (index == null || index >= row.size()) throw new IOException("Missing CSV field: " + name);
    return row.get(index);
  }

  // H&M demo files use one record per line, with standard escaped double quotes.
  static List<String> parseCsv(String line) throws IOException {
    var fields = new ArrayList<String>();
    var field = new StringBuilder();
    boolean quoted = false;
    for (int i = 0; i < line.length(); i++) {
      char c = line.charAt(i);
      if (c == '"') {
        if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
          field.append('"');
          i++;
        } else {
          quoted = !quoted;
        }
      } else if (c == ',' && !quoted) {
        fields.add(field.toString());
        field.setLength(0);
      } else {
        field.append(c);
      }
    }
    if (quoted) throw new IOException("Unclosed quoted field in demo CSV");
    fields.add(field.toString());
    return fields;
  }

  // Source files do not contain sizes, store prices or inventory. Generate stable demo fixtures.
  private static List<Product.ImportedVariant> variants(Article article) {
    var variants = new ArrayList<Product.ImportedVariant>();
    for (String size : sizes(article)) {
      String sku = "DEMO-" + article.id() + "-" + size;
      int hash = Math.floorMod(sku.hashCode(), 50);
      int stock = variants.isEmpty() ? 10 + hash : hash % 9 == 0 ? 0 : 5 + hash;
      variants.add(new Product.ImportedVariant(sku, size, article.color(), stock));
    }
    return List.copyOf(variants);
  }

  private static List<String> sizes(Article article) {
    String group = article.metadata().group();
    String department = article.metadata().department();
    String index = article.metadata().index();
    boolean kids = "Baby/Children".equals(department);
    if ("Shoes".equals(group)) {
      if ("Baby Sizes 50-98".equals(index)) return List.of("18", "19", "20", "21", "22", "23", "24");
      if ("Children Sizes 134-170".equals(index)) return List.of("34", "35", "36", "37", "38", "39", "40");
      if (kids) return List.of("25", "26", "27", "28", "29", "30", "31", "32", "33", "34");
      return "Menswear".equals(department) ? List.of("40", "41", "42", "43", "44", "45")
          : List.of("36", "37", "38", "39", "40", "41");
    }
    if ("Socks & Tights".equals(group)) return kids ? List.of("22-24", "25-27", "28-30", "31-33")
        : List.of("35-38", "39-42", "43-46");
    if ("Bra".equals(article.category())) return List.of("70A", "70B", "75A", "75B", "75C", "80B", "80C", "85B");
    if (group.startsWith("Garment ") || List.of("Underwear", "Nightwear", "Underwear/nightwear", "Swimwear").contains(group)) {
      if ("Baby Sizes 50-98".equals(index)) return BABY;
      if ("Children Sizes 134-170".equals(index)) return YOUTH;
      return kids ? CHILD : APPAREL;
    }
    if (List.of("Belt", "Gloves").contains(article.category())) return List.of("S", "M", "L");
    return List.of("ONE SIZE");
  }

  private static long price(Article article) {
    long base = switch (article.category()) {
      case "Coat", "Jacket", "Blazer", "Outdoor overall" -> 699000;
      case "Sweater", "Hoodie", "Cardigan" -> 349000;
      default -> switch (article.metadata().group()) {
        case "Shoes" -> 499000;
        case "Garment Full body" -> 449000;
        case "Garment Lower body", "Bags" -> 299000;
        case "Nightwear", "Underwear/nightwear", "Swimwear" -> 249000;
        case "Underwear" -> 149000;
        case "Socks & Tights" -> 59000;
        case "Garment Upper body" -> 179000;
        default -> 99000;
      };
    };
    return base + 10000L * Math.floorMod(article.metadata().productCode().hashCode(), 16);
  }
}

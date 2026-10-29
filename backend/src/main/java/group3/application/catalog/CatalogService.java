package group3.application.catalog;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductFilter;
import group3.domain.catalog.ProductSort;
import group3.domain.catalog.ProductVariant;
import group3.domain.order.Order;
import group3.domain.order.OrderItem;
import group3.shared.exception.NotFoundException;
import group3.shared.text.TextUtil;
import group3.shared.validation.Guard;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class CatalogService {

  private static final int SUGGESTION_LIMIT = 4;
  private final UnitOfWork tx;
  private final AccessPolicy access;

  private final Repository<Product> products;
  private final Repository<Category> categories;
  private final Repository<Order> orders;

  public CatalogService(
      Repository<Product> products,
      Repository<Category> categories,
      Repository<Order> orders,
      UnitOfWork tx,
      AccessPolicy access) {
    this.tx = tx;
    this.access = access;
    this.products = products;
    this.categories = categories;
    this.orders = orders;
  }

  public List<Product> browseProducts() {
    return tx.read(
        () -> {
          return products.findAll().stream().filter(Product::isOnSale).collect(Collectors.toList());
        });
  }

  public List<Product> browseAllProducts() {
    return tx.read(
        () -> {
          access.staff();
          return products.findAll();
        });
  }

  public List<Product> searchProducts(String keyword) {
    return tx.read(
        () -> {
          return search(browseProducts(), keyword);
        });
  }

  public List<Product> filterProducts(ProductFilter filter) {
    return filter(browseProducts(), filter);
  }

  public List<Product> sortProducts(List<Product> list, ProductSort sort) {
    Guard.notNull(list, "Danh sách sản phẩm");
    return list.stream()
        .sorted(Guard.notNull(sort, "Kiểu sắp xếp").getComparator())
        .collect(Collectors.toList());
  }

  public Product viewProductDetails(String productId) {
    return tx.read(
        () -> {
          Product product = products.getById(productId);
          if (!product.isOnSale()) {
            throw new NotFoundException("Sản phẩm không tồn tại hoặc đã ngừng bán");
          }
          return product;
        });
  }

  public List<ProductVariant> viewProductVariants(String productId) {
    return tx.read(
        () -> {
          return viewProductDetails(productId).getVariants();
        });
  }

  public List<String> inspectProductImages(String productId) {
    return tx.read(
        () -> {
          return viewProductDetails(productId).getImages();
        });
  }

  public List<Product> viewRelatedProducts(String productId) {
    return tx.read(
        () -> {
          Product product = viewProductDetails(productId);
          Map<Product, Integer> boughtTogether = new HashMap<>();
          for (Order order : orders.findAll()) {
            if (order.getStatus() != group3.domain.order.OrderStatus.DELIVERED
                || !order.getPayment().isPaid()) continue;
            Set<Product> inOrder = new LinkedHashSet<>();
            for (OrderItem item : order.getItems()) {
              inOrder.add(item.getVariant().getProduct());
            }
            if (inOrder.remove(product)) {
              inOrder.stream()
                  .filter(Product::isOnSale)
                  .filter(other -> other.getTotalStock() > 0)
                  .forEach(other -> boughtTogether.merge(other, 1, Integer::sum));
            }
          }
          List<Product> related =
              boughtTogether.entrySet().stream()
                  .sorted(
                      Map.Entry.<Product, Integer>comparingByValue()
                          .reversed()
                          .thenComparing(entry -> entry.getKey().getId()))
                  .map(Map.Entry::getKey)
                  .limit(SUGGESTION_LIMIT)
                  .collect(Collectors.toCollection(ArrayList::new));
          for (Product other : browseProducts()) {
            if (related.size() >= SUGGESTION_LIMIT) {
              break;
            }
            if (other.getTotalStock() > 0
                && !other.equals(product)
                && !related.contains(other)
                && other.getBrand().equalsIgnoreCase(product.getBrand())) {
              related.add(other);
            }
          }
          return related;
        });
  }

  public List<Product> viewSimilarProducts(String productId) {
    return tx.read(
        () -> {
          Product product = viewProductDetails(productId);
          return browseProducts().stream()
              .filter(
                  other ->
                      other.getTotalStock() > 0
                          && !other.equals(product)
                          && other.getCategory().equals(product.getCategory()))
              .sorted(
                  Comparator.comparing(
                      other ->
                          other.getPrice().amount().subtract(product.getPrice().amount()).abs()))
              .limit(SUGGESTION_LIMIT)
              .collect(Collectors.toList());
        });
  }

  public List<Category> getCategories() {
    return tx.read(
        () -> {
          return categories.findAll();
        });
  }

  public record Page(java.util.List<Product> items, String nextCursor, String catalogRevision) {}

  public Page page(String cursor, int limit, String category) {
    return tx.read(
        () -> {
          if (limit < 1 || limit > 50) throw new group3.shared.exception.ValidationException("INVALID_LIMIT");
          long revision = tx.catalogRevision();
          String last = "";
          String filter = group3.shared.crypto.Fingerprint.of(category, "" + limit);
          if (cursor != null) {
            try {
              if (cursor.length() > 1024) throw new IllegalArgumentException();
              String[] parts =
                  new String(
                          java.util.Base64.getUrlDecoder().decode(cursor),
                          java.nio.charset.StandardCharsets.UTF_8)
                      .split("[|]", -1);
              if (parts.length != 3 || !parts[0].equals("" + revision) || !parts[1].equals(filter))
                throw new group3.shared.exception.ConflictException("CURSOR_EXPIRED");
              last = parts[2];
            } catch (IllegalArgumentException e) {
              throw new group3.shared.exception.ValidationException("INVALID_CURSOR");
            }
          }
          final String after = last;
          java.util.List<Product> candidates =
              products.findAll().stream()
                  .filter(Product::isOnSale)
                  .filter(p -> category == null || p.getCategory().getId().equals(category))
                  .filter(p -> p.getId().compareTo(after) > 0)
                  .sorted(java.util.Comparator.comparing(Product::getId))
                  .limit(limit + 1L)
                  .toList();
          java.util.List<Product> selected = candidates.stream().limit(limit).toList();
          String next = null;
          if (candidates.size() > limit)
            next =
                java.util.Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(
                        (revision + "|" + filter + "|" + selected.getLast().getId())
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
          return new Page(selected, next, "" + revision);
        });
  }

  private List<Product> search(List<Product> source, String keyword) {
    String text = Guard.notBlank(keyword, "Từ khóa");
    return source.stream()
        .filter(
            product ->
                TextUtil.containsIgnoreAccents(
                    product.getName()
                        + " "
                        + product.getBrand()
                        + " "
                        + product.getCategory().getName(),
                    text))
        .collect(Collectors.toList());
  }

  private List<Product> filter(List<Product> source, ProductFilter filter) {
    Guard.notNull(filter, "Bộ lọc");
    return source.stream().filter(filter::matches).collect(Collectors.toList());
  }
}

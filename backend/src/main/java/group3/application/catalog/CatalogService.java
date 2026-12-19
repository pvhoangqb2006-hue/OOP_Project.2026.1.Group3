package group3.application.catalog;

import group3.application.port.persistence.CatalogMetadata;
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
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.ValidationException;
import group3.shared.text.TextUtil;
import group3.shared.validation.Guard;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Dịch vụ tra cứu, tìm kiếm, lọc, gợi ý và phân trang sản phẩm. Các truy vấn công khai chỉ hiển thị sản phẩm
 * đang bán.
 */
public class CatalogService {

  // Số sản phẩm tối đa cho mỗi danh sách gợi ý.
  private static final int SUGGESTION_LIMIT = 4;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;

  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Repository lưu danh mục.
  private final Repository<Category> categories;
  // Repository lưu đơn hàng để thống kê các sản phẩm mua cùng.
  private final Repository<Order> orders;
  private final CatalogMetadata metadata;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public CatalogService(
      Repository<Product> products,
      Repository<Category> categories,
      Repository<Order> orders,
      UnitOfWork tx,
      AccessPolicy access) {
    this(products, categories, orders, tx, access, ids -> Map.of());
  }

  public CatalogService(Repository<Product> products, Repository<Category> categories,
      Repository<Order> orders, UnitOfWork tx, AccessPolicy access, CatalogMetadata metadata) {
    this.metadata = metadata;
    this.tx = tx;
    this.access = access;
    this.products = products;
    this.categories = categories;
    this.orders = orders;
  }

  /**
   * Đọc danh sách sản phẩm đang bán để công khai cho khách hàng.
   */
  public List<Product> browseProducts() {
    return tx.read(
        () -> {
          return products.findAll().stream().filter(Product::isOnSale).collect(Collectors.toList());
        });
  }

  /**
   * Cho nhân viên đọc toàn bộ sản phẩm ở mọi trạng thái.
   */
  public List<Product> browseAllProducts() {
    return tx.read(
        () -> {
          access.staff();
          return products.findAll();
        });
  }

  /**
   * Tìm trong các sản phẩm đang bán bằng từ khóa đã chuẩn hóa.
   */
  public List<Product> searchProducts(String keyword) {
    return tx.read(
        () -> {
          return search(browseProducts(), keyword);
        });
  }

  /**
   * Lọc danh sách sản phẩm đang bán bằng bộ điều kiện được cung cấp.
   */
  public List<Product> filterProducts(ProductFilter filter) {
    return filter(browseProducts(), filter);
  }

  /**
   * Tạo danh sách đã sắp theo Comparator được chọn, không sửa danh sách đầu vào.
   */
  public List<Product> sortProducts(List<Product> list, ProductSort sort) {
    Guard.notNull(list, "Danh sách sản phẩm");
    return list.stream()
        .sorted(Guard.notNull(sort, "Kiểu sắp xếp").getComparator())
        .collect(Collectors.toList());
  }

  /**
   * Chỉ trả chi tiết sản phẩm đang bán; ẩn sản phẩm chưa duyệt hoặc đã gỡ bằng lỗi không tìm thấy.
   */
  public Product viewProductDetails(String productId) {
    return tx.catalogRead(
        () -> {
          Product product = products.getById(productId);
          if (!product.isOnSale()) {
            throw new NotFoundException("Sản phẩm không tồn tại hoặc đã ngừng bán");
          }
          return tx.snapshot(product);
        });
  }

  /**
   * Lấy các biến thể của sản phẩm đang bán.
   */
  public List<ProductVariant> viewProductVariants(String productId) {
    return viewProductDetails(productId).getVariants();
  }

  /**
   * Lấy danh sách ảnh của sản phẩm đang bán.
   */
  public List<String> inspectProductImages(String productId) {
    return viewProductDetails(productId).getImages();
  }

  /**
   * Gợi ý tối đa 4 sản phẩm còn hàng theo số đơn đã giao và đã trả tiền mua chung; bổ sung cùng thương hiệu
   * nếu thiếu.
   */
  public List<Product> viewRelatedProducts(String productId) {
    return tx.read(
        () -> {
          Product product = viewProductDetails(productId);
          // Mỗi đơn đã giao và đã trả tiền được tính một lần cho mỗi sản phẩm mua chung.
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
          // Khi dữ liệu mua chung chưa đủ, bổ sung các sản phẩm cùng thương hiệu còn hàng.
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

  /**
   * Gợi ý tối đa 4 sản phẩm cùng danh mục còn hàng, ưu tiên giá gần sản phẩm đang xem.
   */
  public List<Product> viewSimilarProducts(String productId) {
    return tx.catalogRead(
        () -> {
          Product product = viewProductDetails(productId);
          return products.findAll().stream().filter(Product::isOnSale)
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
              .map(tx::snapshot)
              .collect(Collectors.toList());
        });
  }

  /**
   * Đọc toàn bộ danh mục trong giao dịch.
   */
  public List<Category> getCategories() {
    return tx.catalogRead(
        () -> {
          return categories.findAll().stream().map(tx::snapshot).toList();
        });
  }

  /**
   * Kết quả phân trang nội bộ, chứa sản phẩm, con trỏ tiếp và revision danh mục.
   *
   * @param items Các phần tử của trang kết quả.
   * @param nextCursor Con trỏ trang tiếp theo, null nếu không có.
   * @param catalogRevision Phiên bản danh mục dùng khi phân trang.
   * @param total Tổng số sản phẩm khớp trước khi phân trang.
   */
  public record Page(List<Product> items, String nextCursor, String catalogRevision, int total) {}

  public CatalogDirectory directory() {
    return tx.catalogRead(() -> CatalogDirectory.from(
        products.findAll().stream().filter(Product::isOnSale).toList(), metadata));
  }

  /**
   * Phân trang danh sách đang bán, chỉ lọc theo danh mục; giữ cho các client đang dùng API cũ.
   */
  public Page page(String cursor, int limit, String category) {
    return page(CatalogQuery.byCategory(category), cursor, limit);
  }

  /**
   * Tìm, lọc, sắp xếp rồi phân trang danh sách đang bán với giới hạn 1–50. Con trỏ gắn revision catalog, dấu
   * vân tay truy vấn và vị trí đã đọc; catalog hoặc truy vấn thay đổi thì con trỏ cũ hết hiệu lực.
   */
  public Page page(CatalogQuery query, String cursor, int limit) {
    return page(query, cursor, limit, null);
  }

  public Page page(CatalogQuery query, String cursor, int limit, CatalogDirectory.Selection selection) {
    return tx.catalogRead(
        () -> {
          if (limit < 1 || limit > 50) throw new ValidationException("INVALID_LIMIT");
          CatalogQuery criteria = query == null ? CatalogQuery.all() : query;
          long revision = tx.catalogRevision();
          String filter = criteria.fingerprint(limit);
          if (selection != null) {
            filter = Fingerprint.of(filter, selection.fingerprint());
          }
          int offset = cursor == null ? 0 : decodeCursor(cursor, revision, filter);
          var candidates = products.findAll().stream()
              .filter(Product::isOnSale)
              .filter(p -> selection == null || selection.articleIds().contains(p.getId()))
              .filter(criteria::matches);
          if (selection != null) {
            // Choose among matching articles before sorting or paging, so a color/size filter
            // can reveal a different article and no product code spills into a later page.
            var representatives = candidates.collect(Collectors.toMap(
                p -> selection.productKeys().get(p.getId()),
                Function.identity(),
                BinaryOperator.minBy(Comparator.comparing(Product::getId))));
            candidates = representatives.values().stream();
          }
          List<Product> matched = candidates.sorted(criteria.comparator()).toList();
          List<Product> selected = matched.stream().skip(offset).limit(limit).map(tx::snapshot).toList();
          int end = offset + selected.size();
          String next = end < matched.size() ? encodeCursor(revision, filter, end) : null;
          return new Page(selected, next, "" + revision, matched.size());
        });
  }

  /**
   * Tạo con trỏ Base64 gồm revision | dấu vân tay truy vấn | số sản phẩm đã đọc.
   */
  private static String encodeCursor(long revision, String filter, int offset) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(
            (revision + "|" + filter + "|" + offset).getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Giải mã con trỏ; báo INVALID_CURSOR khi sai định dạng và CURSOR_EXPIRED khi catalog hoặc truy vấn đã đổi.
   */
  private static int decodeCursor(String cursor, long revision, String filter) {
    String[] parts;
    try {
      if (cursor.length() > 1024) throw new IllegalArgumentException();
      parts =
          new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8)
              .split("[|]", -1);
    } catch (IllegalArgumentException e) {
      throw new ValidationException("INVALID_CURSOR");
    }
    if (parts.length != 3 || !parts[0].equals("" + revision) || !parts[1].equals(filter))
      throw new ConflictException("CURSOR_EXPIRED");
    try {
      int offset = Integer.parseInt(parts[2]);
      if (offset < 0) throw new NumberFormatException();
      return offset;
    } catch (NumberFormatException e) {
      throw new ValidationException("INVALID_CURSOR");
    }
  }

  /**
   * Tìm từ khóa trong tên, thương hiệu và tên danh mục, không phân biệt hoa/thường hoặc dấu.
   */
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

  /**
   * Giữ các sản phẩm khớp bộ lọc, báo lỗi nếu thiếu bộ lọc.
   */
  private List<Product> filter(List<Product> source, ProductFilter filter) {
    Guard.notNull(filter, "Bộ lọc");
    return source.stream().filter(filter::matches).collect(Collectors.toList());
  }
}

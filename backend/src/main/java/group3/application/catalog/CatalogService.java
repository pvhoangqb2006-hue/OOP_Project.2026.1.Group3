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

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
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
    return tx.read(
        () -> {
          Product product = products.getById(productId);
          if (!product.isOnSale()) {
            throw new NotFoundException("Sản phẩm không tồn tại hoặc đã ngừng bán");
          }
          return product;
        });
  }

  /**
   * Lấy các biến thể của sản phẩm đang bán.
   */
  public List<ProductVariant> viewProductVariants(String productId) {
    return tx.read(
        () -> {
          return viewProductDetails(productId).getVariants();
        });
  }

  /**
   * Lấy danh sách ảnh của sản phẩm đang bán.
   */
  public List<String> inspectProductImages(String productId) {
    return tx.read(
        () -> {
          return viewProductDetails(productId).getImages();
        });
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

  /**
   * Đọc toàn bộ danh mục trong giao dịch.
   */
  public List<Category> getCategories() {
    return tx.read(
        () -> {
          return categories.findAll();
        });
  }

  /**
   * Kết quả phân trang nội bộ, chứa sản phẩm, con trỏ tiếp và revision danh mục.
   *
   * @param items Các phần tử của trang kết quả.
   * @param nextCursor Con trỏ trang tiếp theo, null nếu không có.
   * @param catalogRevision Phiên bản danh mục dùng khi phân trang.
   */
  public record Page(java.util.List<Product> items, String nextCursor, String catalogRevision) {}

  /**
   * Phân trang theo ID với giới hạn 1–50; con trỏ gắn revision, danh mục và kích thước trang để phát hiện dữ
   * liệu cũ.
   */
  public Page page(String cursor, int limit, String category) {
    return tx.read(
        () -> {
          if (limit < 1 || limit > 50) throw new group3.shared.exception.ValidationException("INVALID_LIMIT");
          long revision = tx.catalogRevision();
          String last = "";
          String filter = group3.shared.crypto.Fingerprint.of(category, "" + limit);
          // Con trỏ Base64 chứa revision | dấu vân tay bộ lọc | ID cuối trang trước.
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
          // Lấy dư một phần tử để biết có trang tiếp mà không cần đếm toàn bộ danh sách.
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

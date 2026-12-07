package group3.domain.catalog;

import group3.domain.common.BaseEntity;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Thực thể sản phẩm quản lý thông tin, giá, ảnh, biến thể và trạng thái bán. Các thay đổi thông tin, giá và
 * trạng thái bán tăng revision để kiểm tra xung đột khi duyệt.
 */
public class Product extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Tên danh mục hoặc sản phẩm.
  private String name;
  // Mô tả sản phẩm.
  private String description;
  // Thương hiệu của sản phẩm hoặc điều kiện lọc thương hiệu.
  private String brand;
  // Danh mục sản phẩm hoặc điều kiện lọc danh mục.
  private Category category;
  // Giá bán hiện tại.
  private Money price;
  // Trạng thái hiện tại của đối tượng.
  private ProductStatus status = ProductStatus.PENDING;
  // Danh sách biến thể kích cỡ/màu của sản phẩm.
  private final ArrayList<ProductVariant> variants = new ArrayList<>();
  // Các URL ảnh, ảnh đầu tiên là ảnh chính.
  private final ArrayList<String> images = new ArrayList<>();
  // Thời điểm tạo đối tượng.
  private final Instant createdAt = Instant.now();
  // Số lượng đã bán sau các điều chỉnh trả hàng.
  private int soldCount;
  // Phiên bản tăng khi dữ liệu tương ứng thay đổi, dùng để phát hiện xung đột.
  private long revision;

  /**
   * Trả phiên bản dữ liệu hiện tại.
   */
  public long getRevision() {
    return revision;
  }

  /**
   * Tạo sản phẩm chờ duyệt, kiểm tra thông tin và giá, chuẩn hóa mô tả null thành rỗng.
   */
  public Product(String name, String description, String brand, Category category, Money price) {
    this(java.util.UUID.randomUUID().toString(), name, description, brand, category, price);
  }

  private Product(String id, String name, String description, String brand, Category category,
      Money price) {
    super(id);
    this.name = Guard.notBlank(name, "Tên sản phẩm");
    this.description = description == null ? "" : description.trim();
    this.brand = Guard.notBlank(brand, "Thương hiệu");
    this.category = Guard.notNull(category, "Danh mục");
    this.price = Guard.positive(price, "Giá bán");
  }

  public record ImportedVariant(String sku, String size, String color, int stock) {}

  public static Product importActive(String articleId, String name, String description, String brand,
      Category category, Money price, List<ImportedVariant> variants, List<String> images) {
    Product product = new Product(articleId, name, description, brand, category, price);
    for (ImportedVariant variant : variants) {
      product.addVariant(variant.sku(), variant.size(), variant.color(), variant.stock());
    }
    images.forEach(product::addImage);
    product.activate();
    return product;
  }

  /**
   * Chỉ thêm biến thể khi chờ duyệt; chuẩn hóa kích cỡ và ngăn trùng cặp kích cỡ/màu.
   */
  public ProductVariant addVariant(String size, String color, int stock) {
    return addVariant(java.util.UUID.randomUUID().toString(), size, color, stock);
  }

  private ProductVariant addVariant(String id, String size, String color, int stock) {
    if (status != ProductStatus.PENDING) {
      throw new BusinessRuleException("Chỉ thêm biến thể khi sản phẩm đang chờ duyệt");
    }
    String variantSize = Guard.notBlank(size, "Kích cỡ").toUpperCase(Locale.ROOT);
    String variantColor = Guard.notBlank(color, "Màu sắc");
    boolean exists =
        variants.stream()
            .anyMatch(
                v ->
                    v.getSize().equals(variantSize) && v.getColor().equalsIgnoreCase(variantColor));
    if (exists) {
      throw new BusinessRuleException(
          "Sản phẩm đã có biến thể " + variantSize + " - " + variantColor);
    }
    ProductVariant variant = new ProductVariant(id, this, variantSize, variantColor, stock);
    variants.add(variant);
    return variant;
  }

  /**
   * Tìm biến thể theo ID trong sản phẩm hoặc ném lỗi không tìm thấy.
   */
  public ProductVariant getVariant(String variantId) {
    return variants.stream()
        .filter(v -> v.getId().equals(variantId))
        .findFirst()
        .orElseThrow(() -> new NotFoundException("Không tìm thấy biến thể " + variantId));
  }

  /**
   * Thêm URL ảnh HTTP/HTTPS hợp lệ và không trùng với ảnh đã có.
   */
  public void addImage(String url) {
    String imageUrl = Guard.notBlank(url, "Đường dẫn ảnh");
    if (!imageUrl.startsWith("http://") && !imageUrl.startsWith("https://")) {
      throw new ValidationException("Đường dẫn ảnh phải bắt đầu bằng http:// hoặc https://");
    }
    if (images.contains(imageUrl)) {
      throw new BusinessRuleException("Ảnh này đã có trong sản phẩm");
    }
    images.add(imageUrl);
  }

  /**
   * Xóa URL ảnh đã có; báo lỗi nếu sản phẩm không chứa ảnh đó.
   */
  public void removeImage(String url) {
    if (!images.remove(url)) {
      throw new NotFoundException("Sản phẩm không có ảnh " + url);
    }
  }

  /**
   * Kiểm tra thông tin mới, cập nhật đồng thời rồi tăng revision.
   */
  void updateInfo(String name, String description, String brand, Category category) {
    String newName = Guard.notBlank(name, "Tên sản phẩm");
    String newBrand = Guard.notBlank(brand, "Thương hiệu");
    Category newCategory = Guard.notNull(category, "Danh mục");
    this.name = newName;
    this.description = description == null ? "" : description.trim();
    this.brand = newBrand;
    this.category = newCategory;
    revision++;
  }

  /**
   * Đổi sang giá dương và tăng revision để vô hiệu yêu cầu dựa trên phiên bản cũ.
   */
  void changePrice(Money newPrice) {
    this.price = Guard.positive(newPrice, "Giá bán");
    revision++;
  }

  /**
   * Chuyển sản phẩm chờ duyệt có ít nhất một biến thể sang đang bán và tăng revision.
   */
  void activate() {
    if (status != ProductStatus.PENDING) {
      throw new BusinessRuleException("Sản phẩm không ở trạng thái chờ duyệt");
    }
    if (variants.isEmpty()) {
      throw new BusinessRuleException("Sản phẩm phải có ít nhất một biến thể");
    }
    status = ProductStatus.ACTIVE;
    revision++;
  }

  /**
   * Đánh dấu sản phẩm mới đã bị từ chối trong quy trình duyệt.
   */
  void markRejected() {
    status = ProductStatus.REJECTED;
  }

  /**
   * Chỉ gỡ sản phẩm đang bán và tăng revision.
   */
  void markRemoved() {
    if (status != ProductStatus.ACTIVE) {
      throw new BusinessRuleException("Chỉ gỡ được sản phẩm đang bán");
    }
    status = ProductStatus.REMOVED;
    revision++;
  }

  /**
   * Cộng số lượng đã xác nhận bán vào thống kê sản phẩm.
   */
  public void recordSale(int quantity) {
    soldCount += quantity;
  }

  /**
   * Trừ lượng hàng trả khỏi thống kê đã bán, không để kết quả âm.
   */
  public void recordReturn(int quantity) {
    soldCount = Math.max(0, soldCount - quantity);
  }

  /**
   * Kiểm tra trạng thái đang bán của sản phẩm.
   */
  public boolean isOnSale() {
    return status == ProductStatus.ACTIVE;
  }

  /**
   * Cộng tồn kho của tất cả biến thể sản phẩm.
   */
  public int getTotalStock() {
    return variants.stream().mapToInt(ProductVariant::getStock).sum();
  }

  /**
   * Lấy ảnh đầu tiên làm ảnh chính hoặc trả null nếu chưa có ảnh.
   */
  public String getMainImage() {
    return images.isEmpty() ? null : images.get(0);
  }

  /**
   * Trả tên.
   */
  public String getName() {
    return name;
  }

  /**
   * Trả mô tả.
   */
  public String getDescription() {
    return description;
  }

  /**
   * Trả thương hiệu.
   */
  public String getBrand() {
    return brand;
  }

  /**
   * Trả danh mục.
   */
  public Category getCategory() {
    return category;
  }

  /**
   * Trả giá bán.
   */
  public Money getPrice() {
    return price;
  }

  /**
   * Trả trạng thái hiện tại.
   */
  public ProductStatus getStatus() {
    return status;
  }

  /**
   * Trả danh sách biến thể chỉ đọc.
   */
  public List<ProductVariant> getVariants() {
    return Collections.unmodifiableList(variants);
  }

  /**
   * Trả danh sách URL ảnh chỉ đọc.
   */
  public List<String> getImages() {
    return Collections.unmodifiableList(images);
  }

  /**
   * Trả thời điểm tạo.
   */
  public Instant getCreatedAt() {
    return createdAt;
  }

  /**
   * Trả số lượng đã bán.
   */
  public int getSoldCount() {
    return soldCount;
  }

  /**
   * Trả chuỗi mô tả đối tượng để hiển thị.
   */
  @Override
  public String toString() {
    return name;
  }
}

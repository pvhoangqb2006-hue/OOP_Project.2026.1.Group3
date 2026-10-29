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

public class Product extends BaseEntity {

  private String name;
  private String description;
  private String brand;
  private Category category;
  private Money price;
  private ProductStatus status = ProductStatus.PENDING;
  private final List<ProductVariant> variants = new ArrayList<>();
  private final List<String> images = new ArrayList<>();
  private final Instant createdAt = Instant.now();
  private int soldCount;
  private long revision;

  public long getRevision() {
    return revision;
  }

  public Product(String name, String description, String brand, Category category, Money price) {
    super();
    this.name = Guard.notBlank(name, "Tên sản phẩm");
    this.description = description == null ? "" : description.trim();
    this.brand = Guard.notBlank(brand, "Thương hiệu");
    this.category = Guard.notNull(category, "Danh mục");
    this.price = Guard.positive(price, "Giá bán");
  }

  public ProductVariant addVariant(String size, String color, int stock) {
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
    ProductVariant variant = new ProductVariant(this, variantSize, variantColor, stock);
    variants.add(variant);
    return variant;
  }

  public ProductVariant getVariant(String variantId) {
    return variants.stream()
        .filter(v -> v.getId().equals(variantId))
        .findFirst()
        .orElseThrow(() -> new NotFoundException("Không tìm thấy biến thể " + variantId));
  }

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

  public void removeImage(String url) {
    if (!images.remove(url)) {
      throw new NotFoundException("Sản phẩm không có ảnh " + url);
    }
  }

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

  void changePrice(Money newPrice) {
    this.price = Guard.positive(newPrice, "Giá bán");
    revision++;
  }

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

  void markRejected() {
    status = ProductStatus.REJECTED;
  }

  void markRemoved() {
    if (status != ProductStatus.ACTIVE) {
      throw new BusinessRuleException("Chỉ gỡ được sản phẩm đang bán");
    }
    status = ProductStatus.REMOVED;
    revision++;
  }

  public void recordSale(int quantity) {
    soldCount += quantity;
  }

  public void recordReturn(int quantity) {
    soldCount = Math.max(0, soldCount - quantity);
  }

  public boolean isOnSale() {
    return status == ProductStatus.ACTIVE;
  }

  public int getTotalStock() {
    return variants.stream().mapToInt(ProductVariant::getStock).sum();
  }

  public String getMainImage() {
    return images.isEmpty() ? null : images.get(0);
  }

  public String getName() {
    return name;
  }

  public String getDescription() {
    return description;
  }

  public String getBrand() {
    return brand;
  }

  public Category getCategory() {
    return category;
  }

  public Money getPrice() {
    return price;
  }

  public ProductStatus getStatus() {
    return status;
  }

  public List<ProductVariant> getVariants() {
    return Collections.unmodifiableList(variants);
  }

  public List<String> getImages() {
    return Collections.unmodifiableList(images);
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public int getSoldCount() {
    return soldCount;
  }

  @Override
  public String toString() {
    return name;
  }
}

package group3.domain.catalog;

import group3.domain.account.Staff;
import group3.domain.approval.ChangeRequest;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;

/**
 * Yêu cầu thêm, sửa hoặc gỡ sản phẩm. Dữ liệu đề xuất được lưu riêng và chỉ áp dụng khi quản lý duyệt; sửa/gỡ
 * kiểm tra revision của sản phẩm.
 */
public class ProductChangeRequest extends ChangeRequest {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Các thao tác sản phẩm có thể đề xuất: thêm, sửa hoặc gỡ.
   */
  public enum Action {
    ADD,
    UPDATE,
    REMOVE
  }

  // Thao tác thay đổi sản phẩm được đề xuất.
  private final Action action;
  // Sản phẩm liên quan.
  private final Product product;
  // Phiên bản lúc tạo yêu cầu; dùng để phát hiện dữ liệu đã đổi khi duyệt.
  private final long expectedRevision;
  // Tên sản phẩm đề xuất.
  private final String newName;
  // Mô tả sản phẩm đề xuất.
  private final String newDescription;
  // Thương hiệu đề xuất.
  private final String newBrand;
  // Danh mục đề xuất.
  private final Category newCategory;

  /**
   * Lưu loại thao tác, dữ liệu đề xuất và revision để đối chiếu khi duyệt.
   */
  private ProductChangeRequest(
      Staff requester,
      Action action,
      Product product,
      String newName,
      String newDescription,
      String newBrand,
      Category newCategory) {
    super(requester);
    this.action = action;
    this.product = Guard.notNull(product, "Sản phẩm");
    this.expectedRevision = product.getRevision();
    this.newName = newName;
    this.newDescription = newDescription;
    this.newBrand = newBrand;
    this.newCategory = newCategory;
  }

  /**
   * Tạo yêu cầu thêm sản phẩm chờ duyệt, bắt buộc đã có biến thể.
   */
  public static ProductChangeRequest add(Staff requester, Product product) {
    if (Guard.notNull(product, "Sản phẩm").getStatus() != ProductStatus.PENDING) {
      throw new BusinessRuleException("Sản phẩm mới phải ở trạng thái chờ duyệt");
    }
    if (product.getVariants().isEmpty()) {
      throw new BusinessRuleException("Sản phẩm phải có ít nhất một biến thể");
    }
    return new ProductChangeRequest(requester, Action.ADD, product, null, null, null, null);
  }

  /**
   * Tạo yêu cầu sửa sản phẩm đang bán, lưu thông tin mới đã kiểm tra để chờ duyệt.
   */
  public static ProductChangeRequest update(
      Staff requester,
      Product product,
      String name,
      String description,
      String brand,
      Category category) {
    if (Guard.notNull(product, "Sản phẩm").getStatus() != ProductStatus.ACTIVE) {
      throw new BusinessRuleException("Chỉ sửa được sản phẩm đang bán");
    }
    return new ProductChangeRequest(
        requester,
        Action.UPDATE,
        product,
        Guard.notBlank(name, "Tên sản phẩm"),
        description,
        Guard.notBlank(brand, "Thương hiệu"),
        Guard.notNull(category, "Danh mục"));
  }

  /**
   * Tạo yêu cầu gỡ sản phẩm đang bán.
   */
  public static ProductChangeRequest remove(Staff requester, Product product) {
    if (Guard.notNull(product, "Sản phẩm").getStatus() != ProductStatus.ACTIVE) {
      throw new BusinessRuleException("Chỉ gỡ được sản phẩm đang bán");
    }
    return new ProductChangeRequest(requester, Action.REMOVE, product, null, null, null, null);
  }

  /**
   * Trả sản phẩm liên quan.
   */
  @Override
  public Product getProduct() {
    return product;
  }

  /**
   * Trả loại thao tác sản phẩm.
   */
  public Action getAction() {
    return action;
  }

  /**
   * Tạo mô tả theo thao tác thêm, sửa hoặc gỡ sản phẩm.
   */
  @Override
  public String getDescription() {
    return switch (action) {
      case ADD -> "Thêm sản phẩm mới: " + product.getName();
      case UPDATE -> "Sửa thông tin sản phẩm: " + product.getName() + " → " + newName;
      case REMOVE -> "Gỡ sản phẩm: " + product.getName();
    };
  }

  /**
   * Kiểm tra revision khi sửa/gỡ, sau đó áp dụng thao tác tương ứng vào sản phẩm.
   */
  @Override
  protected void apply() {
    if (action != Action.ADD && (product.getRevision() != expectedRevision))
      throw new group3.shared.exception.ConflictException("CATALOG_CHANGED");
    switch (action) {
      case ADD -> product.activate();
      case UPDATE -> product.updateInfo(newName, newDescription, newBrand, newCategory);
      case REMOVE -> product.markRemoved();
    }
  }

  public Category getNewCategory() {
    return newCategory;
  }

  /**
   * Nếu yêu cầu thêm bị từ chối thì đánh dấu sản phẩm mới là REJECTED.
   */
  @Override
  protected void onRejected() {
    if (action == Action.ADD) {
      product.markRejected();
    }
  }
}

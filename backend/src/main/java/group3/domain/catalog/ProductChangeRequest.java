package group3.domain.catalog;

import group3.domain.account.Staff;
import group3.domain.approval.ChangeRequest;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;

public class ProductChangeRequest extends ChangeRequest {

  public enum Action {
    ADD,
    UPDATE,
    REMOVE
  }

  private final Action action;
  private final Product product;
  private final long expectedRevision;
  private final String newName;
  private final String newDescription;
  private final String newBrand;
  private final Category newCategory;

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

  public static ProductChangeRequest add(Staff requester, Product product) {
    if (Guard.notNull(product, "Sản phẩm").getStatus() != ProductStatus.PENDING) {
      throw new BusinessRuleException("Sản phẩm mới phải ở trạng thái chờ duyệt");
    }
    if (product.getVariants().isEmpty()) {
      throw new BusinessRuleException("Sản phẩm phải có ít nhất một biến thể");
    }
    return new ProductChangeRequest(requester, Action.ADD, product, null, null, null, null);
  }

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

  public static ProductChangeRequest remove(Staff requester, Product product) {
    if (Guard.notNull(product, "Sản phẩm").getStatus() != ProductStatus.ACTIVE) {
      throw new BusinessRuleException("Chỉ gỡ được sản phẩm đang bán");
    }
    return new ProductChangeRequest(requester, Action.REMOVE, product, null, null, null, null);
  }

  @Override
  public Product getProduct() {
    return product;
  }

  public Action getAction() {
    return action;
  }

  @Override
  public String getDescription() {
    return switch (action) {
      case ADD -> "Thêm sản phẩm mới: " + product.getName();
      case UPDATE -> "Sửa thông tin sản phẩm: " + product.getName() + " → " + newName;
      case REMOVE -> "Gỡ sản phẩm: " + product.getName();
    };
  }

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

  @Override
  protected void onRejected() {
    if (action == Action.ADD) {
      product.markRejected();
    }
  }
}

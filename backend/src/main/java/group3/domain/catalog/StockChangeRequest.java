package group3.domain.catalog;

import group3.domain.account.Staff;
import group3.domain.approval.ChangeRequest;
import group3.shared.validation.Guard;

public class StockChangeRequest extends ChangeRequest {

  public enum Type {
    UPDATE_STOCK,
    REQUEST_PRODUCTS
  }

  private final Type type;
  private final ProductVariant variant;
  private final int quantity;
  private final String supplier;
  private final long expectedRevision;

  private StockChangeRequest(
      Staff requester, Type type, ProductVariant variant, int quantity, String supplier) {
    super(requester);
    this.type = type;
    this.variant = Guard.notNull(variant, "Biến thể sản phẩm");
    this.quantity = quantity;
    this.supplier = supplier;
    this.expectedRevision = variant.getRevision();
  }

  public static StockChangeRequest updateStock(
      Staff requester, ProductVariant variant, int newQuantity) {
    Guard.notNegative(newQuantity, "Số lượng tồn kho");
    return new StockChangeRequest(requester, Type.UPDATE_STOCK, variant, newQuantity, null);
  }

  public static StockChangeRequest requestProducts(
      Staff requester, ProductVariant variant, int quantity, String supplier) {
    Guard.positive(quantity, "Số lượng nhập");
    return new StockChangeRequest(
        requester,
        Type.REQUEST_PRODUCTS,
        variant,
        quantity,
        Guard.notBlank(supplier, "Nhà cung cấp"));
  }

  @Override
  public Product getProduct() {
    return variant.getProduct();
  }

  public Type getType() {
    return type;
  }

  public ProductVariant getVariant() {
    return variant;
  }

  public int getQuantity() {
    return quantity;
  }

  public String getSupplier() {
    return supplier;
  }

  @Override
  public String getDescription() {
    return switch (type) {
      case UPDATE_STOCK ->
          "Cập nhật tồn kho " + variant.getLabel() + ": " + variant.getStock() + " → " + quantity;
      case REQUEST_PRODUCTS ->
          "Nhập thêm " + quantity + " " + variant.getLabel() + " từ " + supplier;
    };
  }

  @Override
  protected void apply() {
    if (variant.getRevision() != expectedRevision)
      throw new group3.shared.exception.ConflictException("STOCK_CHANGED");
    switch (type) {
      case UPDATE_STOCK -> variant.setStock(quantity);
      case REQUEST_PRODUCTS -> variant.increaseStock(quantity);
    }
  }
}

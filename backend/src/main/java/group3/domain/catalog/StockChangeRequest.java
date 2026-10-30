package group3.domain.catalog;

import group3.domain.account.Staff;
import group3.domain.approval.ChangeRequest;
import group3.shared.validation.Guard;

/**
 * Yêu cầu đặt lại số tồn hoặc nhập thêm hàng. Khi duyệt, kiểm tra revision của biến thể để tránh ghi đè tồn
 * kho đã thay đổi.
 */
public class StockChangeRequest extends ChangeRequest {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  /**
   * Phân biệt đặt lại tồn kho và yêu cầu nhập thêm hàng.
   */
  public enum Type {
    UPDATE_STOCK,
    REQUEST_PRODUCTS
  }

  // Loại thay đổi kho: đặt lại tồn hoặc nhập thêm.
  private final Type type;
  // Biến thể sản phẩm được tham chiếu.
  private final ProductVariant variant;
  // Số lượng của dòng hoặc thao tác.
  private final int quantity;
  // Nhà cung cấp của yêu cầu nhập hàng.
  private final String supplier;
  // Phiên bản lúc tạo yêu cầu; dùng để phát hiện dữ liệu đã đổi khi duyệt.
  private final long expectedRevision;

  /**
   * Lưu loại yêu cầu, biến thể, số lượng, nhà cung cấp và revision tồn kho.
   */
  private StockChangeRequest(
      Staff requester, Type type, ProductVariant variant, int quantity, String supplier) {
    super(requester);
    this.type = type;
    this.variant = Guard.notNull(variant, "Biến thể sản phẩm");
    this.quantity = quantity;
    this.supplier = supplier;
    this.expectedRevision = variant.getRevision();
  }

  /**
   * Tạo yêu cầu đặt tồn kho về số lượng mới không âm.
   */
  public static StockChangeRequest updateStock(
      Staff requester, ProductVariant variant, int newQuantity) {
    Guard.notNegative(newQuantity, "Số lượng tồn kho");
    return new StockChangeRequest(requester, Type.UPDATE_STOCK, variant, newQuantity, null);
  }

  /**
   * Tạo yêu cầu nhập thêm lượng hàng dương, bắt buộc có nhà cung cấp.
   */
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

  /**
   * Trả sản phẩm liên quan.
   */
  @Override
  public Product getProduct() {
    return variant.getProduct();
  }

  /**
   * Trả loại thay đổi kho.
   */
  public Type getType() {
    return type;
  }

  /**
   * Trả biến thể liên quan.
   */
  public ProductVariant getVariant() {
    return variant;
  }

  /**
   * Trả số lượng.
   */
  public int getQuantity() {
    return quantity;
  }

  /**
   * Trả nhà cung cấp.
   */
  public String getSupplier() {
    return supplier;
  }

  /**
   * Mô tả điều chỉnh tồn kho hoặc nhập thêm hàng từ nhà cung cấp.
   */
  @Override
  public String getDescription() {
    return switch (type) {
      case UPDATE_STOCK ->
          "Cập nhật tồn kho " + variant.getLabel() + ": " + variant.getStock() + " → " + quantity;
      case REQUEST_PRODUCTS ->
          "Nhập thêm " + quantity + " " + variant.getLabel() + " từ " + supplier;
    };
  }

  /**
   * Kiểm tra revision tồn kho rồi đặt lại số tồn hoặc cộng lượng nhập được duyệt.
   */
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

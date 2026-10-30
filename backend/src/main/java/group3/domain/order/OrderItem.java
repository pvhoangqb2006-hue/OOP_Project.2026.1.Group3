package group3.domain.order;

import group3.domain.catalog.ProductVariant;
import group3.shared.money.Money;

/**
 * Dòng đơn hàng chụp lại tên, đơn giá và số lượng lúc tạo. Thành tiền dùng đơn giá đã chốt thay vì giá hiện
 * tại của sản phẩm.
 */
public class OrderItem implements java.io.Serializable {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Biến thể sản phẩm được tham chiếu.
  private final ProductVariant variant;
  // Tên sản phẩm đã chụp khi tạo dòng đơn.
  private final String productName;
  // Đơn giá đã chốt khi tạo dòng đơn.
  private final Money unitPrice;
  // Số lượng của dòng hoặc thao tác.
  private final int quantity;

  /**
   * Chụp tên và đơn giá của biến thể tại lúc tạo dòng đơn hàng.
   */
  OrderItem(ProductVariant variant, int quantity) {
    this.variant = variant;
    this.productName = variant.getProduct().getName();
    this.unitPrice = variant.getProduct().getPrice();
    this.quantity = quantity;
  }

  /**
   * Tính thành tiền theo đơn giá đã chốt và số lượng của dòng đơn.
   */
  public Money getSubtotal() {
    return unitPrice.times(quantity);
  }

  /**
   * Trả biến thể liên quan.
   */
  public ProductVariant getVariant() {
    return variant;
  }

  /**
   * Trả tên sản phẩm đã chốt.
   */
  public String getProductName() {
    return productName;
  }

  /**
   * Trả đơn giá đã chốt.
   */
  public Money getUnitPrice() {
    return unitPrice;
  }

  /**
   * Trả số lượng.
   */
  public int getQuantity() {
    return quantity;
  }
}

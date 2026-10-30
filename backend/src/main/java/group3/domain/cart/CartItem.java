package group3.domain.cart;

import group3.domain.catalog.ProductVariant;
import group3.shared.money.Money;

/**
 * Một dòng giỏ hàng gồm biến thể và số lượng. Thành tiền dùng giá hiện tại của sản phẩm; việc sửa số lượng
 * được giới hạn trong package giỏ hàng.
 */
public class CartItem implements java.io.Serializable {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Biến thể sản phẩm được tham chiếu.
  private final ProductVariant variant;
  // Số lượng của dòng hoặc thao tác.
  private int quantity;

  /**
   * Tạo dòng giỏ từ biến thể và số lượng đã được Cart kiểm tra.
   */
  CartItem(ProductVariant variant, int quantity) {
    this.variant = variant;
    this.quantity = quantity;
  }

  /**
   * Cập nhật số lượng nội bộ; Cart chịu trách nhiệm kiểm tra điều kiện trước khi gọi.
   */
  void setQuantity(int quantity) {
    this.quantity = quantity;
  }

  /**
   * Tính giá hiện tại của sản phẩm nhân với số lượng trong giỏ.
   */
  public Money getSubtotal() {
    return variant.getProduct().getPrice().times(quantity);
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
}

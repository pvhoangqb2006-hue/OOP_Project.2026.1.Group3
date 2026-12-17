package group3.domain.catalog;

import group3.domain.common.BaseEntity;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;

/**
 * Biến thể sản phẩm theo kích cỡ và màu sắc (SKU), có tồn kho và revision riêng để kiểm soát thay đổi kho.
 */
public class ProductVariant extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Sản phẩm liên quan.
  private final Product product;
  // Kích cỡ biến thể hoặc điều kiện lọc kích cỡ.
  private final String size;
  // Màu biến thể hoặc điều kiện lọc màu.
  private final String color;
  // Số lượng tồn kho hiện tại.
  private int stock;
  // Phiên bản tăng khi dữ liệu tương ứng thay đổi, dùng để phát hiện xung đột.
  private long revision;

  /**
   * Trả phiên bản dữ liệu hiện tại.
   */
  public long getRevision() {
    return revision;
  }

  /**
   * Tạo biến thể nội bộ của sản phẩm với số tồn không âm.
   */
  ProductVariant(String id, Product product, String size, String color, int stock) {
    super(id);
    this.product = product;
    this.size = size;
    this.color = color;
    this.stock = Guard.notNegative(stock, "Số lượng tồn kho");
  }

  /**
   * Chỉ báo có hàng khi sản phẩm đang bán và số tồn lớn hơn 0.
   */
  public boolean isInStock() {
    return product.isOnSale() && stock > 0;
  }

  /**
   * Kiểm tra sản phẩm đang bán và đủ tồn kho cho số lượng yêu cầu.
   */
  public void checkCanSell(int quantity) {
    Guard.positive(quantity, "Số lượng");
    if (!product.isOnSale()) {
      throw new BusinessRuleException("Sản phẩm " + product.getName() + " hiện không bán");
    }
    if (quantity > stock) {
      throw new BusinessRuleException(getLabel() + " chỉ còn " + stock + " sản phẩm");
    }
  }

  /**
   * Cộng lượng nhập dương, phát hiện tràn số và tăng revision tồn kho.
   */
  public void increaseStock(int quantity) {
    stock = Math.addExact(stock, Guard.positive(quantity, "Số lượng"));
    revision++;
  }

  /**
   * Trừ lượng xuất dương khi đủ tồn kho rồi tăng revision.
   */
  public void decreaseStock(int quantity) {
    Guard.positive(quantity, "Số lượng");
    if (quantity > stock) {
      throw new BusinessRuleException(getLabel() + " chỉ còn " + stock + " sản phẩm");
    }
    stock -= quantity;
    revision++;
  }

  /**
   * Đặt tồn kho về số không âm và tăng revision; dùng khi duyệt điều chỉnh kho.
   */
  void setStock(int quantity) {
    stock = Guard.notNegative(quantity, "Số lượng tồn kho");
    revision++;
  }

  /**
   * Ghép tên sản phẩm, kích cỡ và màu sắc thành nhãn biến thể.
   */
  public String getLabel() {
    return product.getName() + " (" + size + " - " + color + ")";
  }

  /**
   * Trả sản phẩm liên quan.
   */
  public Product getProduct() {
    return product;
  }

  /**
   * Trả kích cỡ.
   */
  public String getSize() {
    return size;
  }

  /**
   * Trả màu sắc.
   */
  public String getColor() {
    return color;
  }

  /**
   * Trả tồn kho.
   */
  public int getStock() {
    return stock;
  }

  /**
   * Trả chuỗi mô tả đối tượng để hiển thị.
   */
  @Override
  public String toString() {
    return getLabel();
  }
}

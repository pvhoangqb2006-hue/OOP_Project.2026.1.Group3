package group3.domain.catalog;

import group3.domain.account.Staff;
import group3.domain.approval.ChangeRequest;
import group3.shared.exception.BusinessRuleException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;

/**
 * Yêu cầu đổi giá lưu giá cũ, giá mới và revision lúc lập yêu cầu; chỉ đổi giá khi duyệt và sản phẩm chưa bị
 * thay đổi.
 */
public class PriceChangeRequest extends ChangeRequest {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Sản phẩm liên quan.
  private final Product product;
  // Phiên bản lúc tạo yêu cầu; dùng để phát hiện dữ liệu đã đổi khi duyệt.
  private final long expectedRevision;
  // Giá tại thời điểm lập yêu cầu.
  private final Money oldPrice;
  // Giá mới đề xuất.
  private final Money newPrice;

  /**
   * Chụp giá/revision hiện tại và bắt buộc giá đề xuất dương, khác giá cũ.
   */
  public PriceChangeRequest(Staff requester, Product product, Money newPrice) {
    super(requester);
    this.product = Guard.notNull(product, "Sản phẩm");
    this.expectedRevision = product.getRevision();
    this.oldPrice = product.getPrice();
    this.newPrice = Guard.positive(newPrice, "Giá mới");
    if (newPrice.equals(oldPrice)) {
      throw new BusinessRuleException("Giá mới phải khác giá hiện tại");
    }
  }

  /**
   * Trả sản phẩm liên quan.
   */
  @Override
  public Product getProduct() {
    return product;
  }

  /**
   * Trả giá lúc lập yêu cầu.
   */
  public Money getOldPrice() {
    return oldPrice;
  }

  /**
   * Trả giá đề xuất.
   */
  public Money getNewPrice() {
    return newPrice;
  }

  /**
   * Mô tả tên sản phẩm cùng giá cũ và giá đề xuất.
   */
  @Override
  public String getDescription() {
    return "Đổi giá " + product.getName() + ": " + oldPrice + " → " + newPrice;
  }

  /**
   * Chỉ đổi giá khi revision sản phẩm vẫn trùng với lúc lập yêu cầu.
   */
  @Override
  protected void apply() {
    if (product.getRevision() != expectedRevision)
      throw new group3.shared.exception.ConflictException("CATALOG_CHANGED");
    product.changePrice(newPrice);
  }
}

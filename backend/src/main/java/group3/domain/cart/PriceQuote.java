package group3.domain.cart;

import group3.domain.account.Customer;
import group3.domain.common.BaseEntity;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Ảnh chụp giá của giỏ tại một phiên bản cụ thể, gắn với chủ sở hữu và thời hạn. Dùng để phát hiện giỏ hoặc
 * giá đã đổi trước khi đặt hàng.
 */
public final class PriceQuote extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // ID khách hàng sở hữu báo giá.
  private final String owner;
  // Phiên bản giỏ tại thời điểm chụp dữ liệu.
  private final long cartRevision;
  // Thời điểm hết hiệu lực.
  private final Instant expiresAt;
  // Bảng đơn giá đã chụp theo ID biến thể.
  private final HashMap<String, Money> prices;

  /**
   * Chụp ID khách hàng, revision giỏ và giá từng SKU cùng thời hạn báo giá.
   */
  public PriceQuote(Customer customer, Instant expiresAt) {
    this.owner = customer.getId();
    this.cartRevision = customer.getCart().getRevision();
    this.expiresAt = expiresAt;
    Map<String, Money> values = new HashMap<>();
    for (CartItem item : customer.getCart().getItems())
      values.put(item.getVariant().getId(), item.getVariant().getProduct().getPrice());
    this.prices = new HashMap<>(values);
  }

  /**
   * Kiểm tra chủ báo giá, thời hạn, revision và giá từng dòng; ném lỗi xung đột nếu dữ liệu đã thay đổi.
   */
  public void verify(Customer customer, long expectedRevision, Instant now) {
    if (!owner.equals(customer.getId())) throw new ConflictException("QUOTE_OWNER_MISMATCH");
    if (!now.isBefore(expiresAt)) throw new ConflictException("QUOTE_EXPIRED");
    if (cartRevision != expectedRevision || customer.getCart().getRevision() != expectedRevision)
      throw new ConflictException("CART_REVISION_MISMATCH");
    // Giỏ giữ nguyên revision vẫn có thể gặp thay đổi giá từ phía quản trị sản phẩm.
    for (CartItem item : customer.getCart().getItems()) {
      if (!item.getVariant().getProduct().getPrice().equals(prices.get(item.getVariant().getId())))
        throw new ConflictException("PRICE_CHANGED");
    }
  }

  /**
   * Trả thời điểm hết hạn.
   */
  public Instant getExpiresAt() {
    return expiresAt;
  }
}

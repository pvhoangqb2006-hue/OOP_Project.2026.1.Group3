package group3.domain.cart;

import group3.domain.catalog.ProductVariant;
import group3.domain.common.BaseEntity;
import group3.domain.order.OrderItem;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.NotFoundException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Quản lý các dòng hàng, số lượng và tổng tiền hiện tại của giỏ. Revision tăng khi giỏ thay đổi để phát hiện
 * thao tác dựa trên dữ liệu cũ.
 */
public class Cart extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Giới hạn số lượng cho mỗi biến thể trong giỏ.
  public static final int MAX_QUANTITY = 99;
  // Phiên bản tăng khi dữ liệu tương ứng thay đổi, dùng để phát hiện xung đột.
  private long revision;

  /**
   * Trả phiên bản dữ liệu hiện tại.
   */
  public long getRevision() {
    return revision;
  }

  // Các dòng hàng thuộc đối tượng.
  private final ArrayList<CartItem> items = new ArrayList<>();

  /**
   * Thêm biến thể hoặc cộng số lượng vào dòng có sẵn; kiểm tra tràn số, giới hạn mua và tồn kho trước khi
   * tăng revision.
   */
  public void add(ProductVariant variant, int quantity) {
    Guard.notNull(variant, "Sản phẩm");
    Guard.positive(quantity, "Số lượng");
    CartItem existing = find(variant);
    int newQuantity;
    try {
      newQuantity = Math.addExact(quantity, existing == null ? 0 : existing.getQuantity());
    } catch (ArithmeticException e) {
      throw new BusinessRuleException("INVALID_QUANTITY");
    }
    checkQuantity(variant, newQuantity);
    if (existing == null) {
      items.add(new CartItem(variant, newQuantity));
    } else {
      existing.setQuantity(newQuantity);
    }
    revision++;
  }

  /**
   * Đặt số lượng mới hợp lệ cho dòng đã có; giữ nguyên revision nếu số lượng không đổi.
   */
  public void updateQuantity(ProductVariant variant, int quantity) {
    CartItem item = get(variant);
    Guard.positive(quantity, "Số lượng");
    checkQuantity(variant, quantity);
    if (item.getQuantity() == quantity) return;
    item.setQuantity(quantity);
    revision++;
  }

  /**
   * Xóa dòng ứng với biến thể và chỉ tăng revision khi thực sự xóa được.
   */
  public void remove(ProductVariant variant) {
    if (items.removeIf(item -> item.getVariant().equals(variant))) revision++;
  }

  /**
   * Trả danh sách dòng hàng chỉ đọc để việc thêm/xóa phải qua các phương thức của giỏ.
   */
  public List<CartItem> getItems() {
    return Collections.unmodifiableList(items);
  }

  /**
   * Cộng thành tiền các dòng theo giá sản phẩm hiện tại.
   */
  public Money getTotal() {
    Money total = Money.ZERO;
    for (CartItem item : items) {
      total = total.plus(item.getSubtotal());
    }
    return total;
  }

  /**
   * Cộng số lượng sản phẩm của tất cả dòng giỏ.
   */
  public int getTotalQuantity() {
    return items.stream().mapToInt(CartItem::getQuantity).sum();
  }

  /**
   * Kiểm tra giỏ chưa có dòng hàng nào.
   */
  public boolean isEmpty() {
    return items.isEmpty();
  }

  /**
   * Trừ các số lượng đã mua khỏi giỏ, xóa dòng hết số lượng và giữ phần hàng chưa mua.
   */
  public void completePurchase(List<OrderItem> purchased) {
    // Trừ đúng phần đã mua để không xóa các số lượng còn lại trong giỏ hiện tại.
    for (OrderItem line : purchased) {
      CartItem current = find(line.getVariant());
      if (current != null) {
        int remaining = current.getQuantity() - line.getQuantity();
        if (remaining <= 0) items.remove(current);
        else current.setQuantity(remaining);
      }
    }
    revision++;
  }

  /**
   * Gộp các dòng của giỏ khác vào giỏ này khi khách đăng nhập. Số lượng được cộng dồn nhưng không vượt giới
   * hạn mua và tồn kho; dòng của sản phẩm đã ngừng bán bị bỏ qua. Trả số dòng đã gộp được.
   */
  public int mergeFrom(Cart other) {
    Guard.notNull(other, "Giỏ hàng");
    int merged = 0;
    for (CartItem incoming : other.items) {
      ProductVariant variant = incoming.getVariant();
      if (!variant.getProduct().isOnSale()) continue;
      CartItem existing = find(variant);
      int current = existing == null ? 0 : existing.getQuantity();
      int wanted = (int) Math.min((long) current + incoming.getQuantity(), MAX_QUANTITY);
      int target = Math.min(wanted, variant.getStock());
      if (target <= current) continue;
      if (existing == null) items.add(new CartItem(variant, target));
      else existing.setQuantity(target);
      merged++;
    }
    if (merged > 0) revision++;
    return merged;
  }

  /**
   * Giới hạn tối đa 99 chiếc cho mỗi biến thể và kiểm tra biến thể có thể bán đủ số lượng.
   */
  private void checkQuantity(ProductVariant variant, int quantity) {
    if (quantity > MAX_QUANTITY) {
      throw new BusinessRuleException(
          "Mỗi sản phẩm chỉ được mua tối đa " + MAX_QUANTITY + " chiếc");
    }
    variant.checkCanSell(quantity);
  }

  /**
   * Tìm dòng giỏ theo biến thể; trả null nếu chưa có.
   */
  private CartItem find(ProductVariant variant) {
    return items.stream()
        .filter(item -> item.getVariant().equals(variant))
        .findFirst()
        .orElse(null);
  }

  /**
   * Lấy dòng giỏ theo biến thể hoặc ném lỗi không tìm thấy.
   */
  private CartItem get(ProductVariant variant) {
    CartItem item = find(variant);
    if (item == null) {
      throw new NotFoundException("Sản phẩm không có trong giỏ hàng");
    }
    return item;
  }
}

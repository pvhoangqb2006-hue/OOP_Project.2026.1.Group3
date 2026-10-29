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

public class Cart extends BaseEntity {

  public static final int MAX_QUANTITY = 99;
  private long revision;

  public long getRevision() {
    return revision;
  }

  private final List<CartItem> items = new ArrayList<>();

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

  public void updateQuantity(ProductVariant variant, int quantity) {
    CartItem item = get(variant);
    Guard.positive(quantity, "Số lượng");
    checkQuantity(variant, quantity);
    if (item.getQuantity() == quantity) return;
    item.setQuantity(quantity);
    revision++;
  }

  public void remove(ProductVariant variant) {
    if (items.removeIf(item -> item.getVariant().equals(variant))) revision++;
  }

  public List<CartItem> getItems() {
    return Collections.unmodifiableList(items);
  }

  public Money getTotal() {
    Money total = Money.ZERO;
    for (CartItem item : items) {
      total = total.plus(item.getSubtotal());
    }
    return total;
  }

  public int getTotalQuantity() {
    return items.stream().mapToInt(CartItem::getQuantity).sum();
  }

  public boolean isEmpty() {
    return items.isEmpty();
  }

  void clear() {
    items.clear();
    revision++;
  }

  public void completePurchase(List<OrderItem> purchased) {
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

  private void checkQuantity(ProductVariant variant, int quantity) {
    if (quantity > MAX_QUANTITY) {
      throw new BusinessRuleException(
          "Mỗi sản phẩm chỉ được mua tối đa " + MAX_QUANTITY + " chiếc");
    }
    variant.checkCanSell(quantity);
  }

  private CartItem find(ProductVariant variant) {
    return items.stream()
        .filter(item -> item.getVariant().equals(variant))
        .findFirst()
        .orElse(null);
  }

  private CartItem get(ProductVariant variant) {
    CartItem item = find(variant);
    if (item == null) {
      throw new NotFoundException("Sản phẩm không có trong giỏ hàng");
    }
    return item;
  }
}

package group3.domain.wishlist;

import group3.domain.common.BaseEntity;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Danh sách sản phẩm yêu thích của một chủ sở hữu (tài khoản hoặc hồ sơ ẩn danh). ID của thực thể chính là
 * khóa chủ sở hữu nên mỗi chủ chỉ có một danh sách.
 */
public final class Wishlist extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Số sản phẩm yêu thích tối đa của một chủ sở hữu.
  public static final int MAX_ITEMS = 200;

  // Thời điểm thêm theo ID sản phẩm, giữ thứ tự thêm.
  private final LinkedHashMap<String, Instant> items = new LinkedHashMap<>();

  /**
   * Một sản phẩm trong danh sách yêu thích.
   *
   * @param productId ID sản phẩm.
   * @param addedAt Thời điểm thêm vào danh sách.
   */
  public record Item(String productId, Instant addedAt) {}

  /**
   * Tạo danh sách rỗng cho khóa chủ sở hữu.
   */
  public Wishlist(String ownerKey) {
    super(ownerKey);
  }

  /**
   * Thêm sản phẩm nếu chưa có; trả false khi sản phẩm đã nằm trong danh sách.
   */
  public boolean add(String productId, Instant now) {
    String id = Guard.notBlank(productId, "Sản phẩm");
    if (items.containsKey(id)) return false;
    if (items.size() >= MAX_ITEMS) throw new BusinessRuleException("WISHLIST_FULL");
    items.put(id, Guard.notNull(now, "Thời điểm"));
    return true;
  }

  /**
   * Bỏ sản phẩm khỏi danh sách; trả false nếu sản phẩm không có trong danh sách.
   */
  public boolean remove(String productId) {
    return items.remove(productId) != null;
  }

  /**
   * Kiểm tra sản phẩm đã được yêu thích.
   */
  public boolean contains(String productId) {
    return items.containsKey(productId);
  }

  /**
   * Gộp danh sách khác vào, giữ thời điểm thêm sớm nhất và bỏ phần vượt giới hạn.
   */
  public void mergeFrom(Wishlist other) {
    Guard.notNull(other, "Danh sách yêu thích");
    for (Map.Entry<String, Instant> entry : other.items.entrySet()) {
      Instant existing = items.get(entry.getKey());
      if (existing != null) {
        if (entry.getValue().isBefore(existing)) items.put(entry.getKey(), entry.getValue());
      } else if (items.size() < MAX_ITEMS) {
        items.put(entry.getKey(), entry.getValue());
      }
    }
  }

  /**
   * Trả các sản phẩm theo thứ tự mới thêm trước.
   */
  public List<Item> getItems() {
    List<Item> result = new ArrayList<>();
    items.forEach((id, at) -> result.add(new Item(id, at)));
    result.sort(Comparator.comparing(Item::addedAt).reversed().thenComparing(Item::productId));
    return List.copyOf(result);
  }

  /**
   * Trả số sản phẩm trong danh sách.
   */
  public int size() {
    return items.size();
  }
}

package group3.domain.tracking;

import group3.domain.catalog.Product;
import group3.domain.common.BaseEntity;
import group3.shared.validation.Guard;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Hồ sơ hành vi của một chủ sở hữu, cộng điểm sở thích theo danh mục và thương hiệu, giữ các sản phẩm vừa xem
 * gần đây. Dịch vụ gợi ý đọc hồ sơ này để cá nhân hóa kết quả.
 */
public final class BehaviorProfile extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Số sản phẩm vừa tương tác được giữ lại.
  public static final int RECENT_LIMIT = 20;

  // Điểm sở thích theo ID danh mục.
  private final HashMap<String, Integer> categoryScores = new HashMap<>();
  // Điểm sở thích theo thương hiệu đã chuẩn hóa chữ thường.
  private final HashMap<String, Integer> brandScores = new HashMap<>();
  // ID sản phẩm vừa tương tác, mới nhất ở đầu.
  private final ArrayList<String> recentProducts = new ArrayList<>();
  // Tổng số sự kiện đã ghi nhận.
  private int eventCount;
  // Thời điểm sự kiện gần nhất.
  private Instant lastEventAt;

  /**
   * Tạo hồ sơ rỗng cho khóa chủ sở hữu.
   */
  public BehaviorProfile(String ownerKey) {
    super(ownerKey);
  }

  /**
   * Cộng trọng số của loại sự kiện vào danh mục/thương hiệu của sản phẩm và cập nhật danh sách vừa xem.
   */
  public void record(EventType type, Product product, Instant at) {
    Guard.notNull(type, "Event type");
    Guard.notNull(product, "Sản phẩm");
    eventCount++;
    if (lastEventAt == null || at.isAfter(lastEventAt)) lastEventAt = at;
    if (type.getWeight() > 0) {
      categoryScores.merge(product.getCategory().getId(), type.getWeight(), Integer::sum);
      brandScores.merge(product.getBrand().toLowerCase(Locale.ROOT), type.getWeight(), Integer::sum);
    }
    if (type != EventType.IMPRESSION && type != EventType.REMOVE_FROM_CART) remember(product.getId());
  }

  /**
   * Cộng dồn điểm và danh sách vừa xem của hồ sơ khác, dùng khi gộp hồ sơ ẩn danh vào tài khoản.
   */
  public void mergeFrom(BehaviorProfile other) {
    Guard.notNull(other, "Hồ sơ hành vi");
    other.categoryScores.forEach((key, value) -> categoryScores.merge(key, value, Integer::sum));
    other.brandScores.forEach((key, value) -> brandScores.merge(key, value, Integer::sum));
    List<String> incoming = new ArrayList<>(other.recentProducts);
    Collections.reverse(incoming);
    incoming.forEach(this::remember);
    eventCount += other.eventCount;
    if (other.lastEventAt != null && (lastEventAt == null || other.lastEventAt.isAfter(lastEventAt)))
      lastEventAt = other.lastEventAt;
  }

  /**
   * Trả tối đa n ID danh mục có điểm cao nhất.
   */
  public List<String> topCategories(int n) {
    return top(categoryScores, n);
  }

  /**
   * Trả tối đa n thương hiệu có điểm cao nhất.
   */
  public List<String> topBrands(int n) {
    return top(brandScores, n);
  }

  /**
   * Trả các sản phẩm vừa tương tác, mới nhất trước.
   */
  public List<String> getRecentProducts() {
    return List.copyOf(recentProducts);
  }

  /**
   * Trả tổng số sự kiện đã ghi nhận.
   */
  public int getEventCount() {
    return eventCount;
  }

  /**
   * Trả thời điểm sự kiện gần nhất, null nếu chưa có.
   */
  public Instant getLastEventAt() {
    return lastEventAt;
  }

  /**
   * Đưa sản phẩm lên đầu danh sách vừa xem, bỏ bản trùng và phần vượt giới hạn.
   */
  private void remember(String productId) {
    recentProducts.remove(productId);
    recentProducts.add(0, productId);
    while (recentProducts.size() > RECENT_LIMIT) recentProducts.remove(recentProducts.size() - 1);
  }

  /**
   * Sắp khóa theo điểm giảm dần, khóa nhỏ hơn đứng trước khi bằng điểm.
   */
  private static List<String> top(Map<String, Integer> scores, int n) {
    return scores.entrySet().stream()
        .sorted(
            Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry.comparingByKey()))
        .limit(Math.max(0, n))
        .map(Map.Entry::getKey)
        .toList();
  }
}

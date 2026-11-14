package group3.domain.recommendation;

import group3.domain.common.BaseEntity;
import group3.shared.validation.Guard;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Bản ghi kiểm tra của một lượt gợi ý: vị trí, phiên bản thành phần gợi ý, danh sách sản phẩm trả về, có
 * dùng phương án dự phòng hay không và thời gian xử lý. Client gửi lại ID này trong sự kiện hiển thị/nhấn.
 */
public final class RecommendationRecord extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Vị trí hiển thị gợi ý.
  private final RecommendationPlacement placement;
  // Khóa chủ sở hữu nếu xác định được, null với khách chưa có phiên.
  private final String ownerKey;
  // Sản phẩm gốc khi gợi ý liên quan, có thể null.
  private final String anchorProductId;
  // Phiên bản thành phần đã tạo kết quả.
  private final String componentVersion;
  // ID sản phẩm theo thứ tự trả cho client.
  private final ArrayList<String> productIds;
  // Lý do dùng phương án dự phòng, null nếu dùng kết quả của thành phần gợi ý.
  private final String fallbackReason;
  // Thời gian xử lý của cả lượt gợi ý tính bằng mili giây.
  private final long latencyMillis;
  // Thời điểm tạo bản ghi.
  private final Instant createdAt;

  /**
   * Lưu kết quả đã được kiểm tra và lọc của một lượt gợi ý.
   */
  public RecommendationRecord(
      String requestId,
      RecommendationPlacement placement,
      String ownerKey,
      String anchorProductId,
      String componentVersion,
      List<String> productIds,
      String fallbackReason,
      long latencyMillis,
      Instant createdAt) {
    super(requestId);
    this.placement = Guard.notNull(placement, "Placement");
    this.ownerKey = ownerKey;
    this.anchorProductId = anchorProductId;
    this.componentVersion = Guard.notBlank(componentVersion, "Version");
    this.productIds = new ArrayList<>(Guard.notNull(productIds, "Products"));
    this.fallbackReason = fallbackReason;
    this.latencyMillis = Math.max(0, latencyMillis);
    this.createdAt = Guard.notNull(createdAt, "Created at");
  }

  /**
   * Kiểm tra lượt gợi ý có dùng phương án dự phòng.
   */
  public boolean isFallback() {
    return fallbackReason != null;
  }

  /**
   * Kiểm tra sản phẩm có nằm trong kết quả đã trả cho client.
   */
  public boolean contains(String productId) {
    return productIds.contains(productId);
  }

  /**
   * Trả vị trí hiển thị.
   */
  public RecommendationPlacement getPlacement() {
    return placement;
  }

  /**
   * Trả khóa chủ sở hữu, có thể null.
   */
  public String getOwnerKey() {
    return ownerKey;
  }

  /**
   * Trả ID sản phẩm gốc, có thể null.
   */
  public String getAnchorProductId() {
    return anchorProductId;
  }

  /**
   * Trả phiên bản thành phần gợi ý.
   */
  public String getComponentVersion() {
    return componentVersion;
  }

  /**
   * Trả danh sách ID sản phẩm chỉ đọc.
   */
  public List<String> getProductIds() {
    return List.copyOf(productIds);
  }

  /**
   * Trả lý do dùng phương án dự phòng, null nếu không dùng.
   */
  public String getFallbackReason() {
    return fallbackReason;
  }

  /**
   * Trả thời gian xử lý.
   */
  public long getLatencyMillis() {
    return latencyMillis;
  }

  /**
   * Trả thời điểm tạo.
   */
  public Instant getCreatedAt() {
    return createdAt;
  }
}

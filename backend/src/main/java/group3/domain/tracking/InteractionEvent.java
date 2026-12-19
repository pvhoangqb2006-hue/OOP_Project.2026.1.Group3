package group3.domain.tracking;

import group3.domain.common.BaseEntity;
import group3.shared.crypto.Fingerprint;
import group3.shared.validation.Guard;
import java.time.Instant;

/**
 * Một sự kiện hành vi đã được chấp nhận. ID là event_id do client hoặc backend tạo nên gửi lại cùng sự kiện sẽ
 * không bị lưu hai lần; dấu vân tay giúp phát hiện cùng ID nhưng khác nội dung.
 */
public final class InteractionEvent extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Khóa chủ sở hữu: tài khoản hoặc hồ sơ ẩn danh.
  private final String ownerKey;
  // Loại hành vi.
  private final EventType type;
  // ID sản phẩm liên quan.
  private final String productId;
  // ID lượt gợi ý đã hiển thị sản phẩm, có thể null.
  private final String recommendationRequestId;
  // Thời gian xem tính bằng mili giây, chỉ dùng cho VIEW.
  private final Long dwellMillis;
  // Thời điểm hành vi xảy ra theo client hoặc backend.
  private final Instant occurredAt;
  // Thời điểm backend nhận sự kiện.
  private final Instant receivedAt;
  // True nếu backend tự ghi, false nếu client gửi lên.
  private final boolean fromBackend;
  // Dấu vân tay nội dung để so sánh khi nhận lại cùng event_id.
  private final String fingerprint;

  /**
   * Tạo sự kiện đã được dịch vụ kiểm tra hợp lệ và tính dấu vân tay nội dung.
   */
  public InteractionEvent(
      String eventId,
      String ownerKey,
      EventType type,
      String productId,
      String recommendationRequestId,
      Long dwellMillis,
      Instant occurredAt,
      Instant receivedAt,
      boolean fromBackend) {
    this(eventId, ownerKey, type, productId, recommendationRequestId, dwellMillis, occurredAt,
        receivedAt, fromBackend, null);
  }

  /** Restore the original fingerprint because SQL timestamps have microsecond precision. */
  public InteractionEvent(
      String eventId,
      String ownerKey,
      EventType type,
      String productId,
      String recommendationRequestId,
      Long dwellMillis,
      Instant occurredAt,
      Instant receivedAt,
      boolean fromBackend,
      String storedFingerprint) {
    super(eventId);
    this.ownerKey = Guard.notBlank(ownerKey, "Owner");
    this.type = Guard.notNull(type, "Event type");
    this.productId = Guard.notBlank(productId, "Product");
    this.recommendationRequestId = recommendationRequestId;
    this.dwellMillis = dwellMillis;
    this.occurredAt = Guard.notNull(occurredAt, "Occurred at");
    this.receivedAt = Guard.notNull(receivedAt, "Received at");
    this.fromBackend = fromBackend;
    this.fingerprint = storedFingerprint != null ? storedFingerprint
        : fingerprintOf(ownerKey, type, productId, recommendationRequestId, dwellMillis, occurredAt);
  }

  /** Add server-measured dwell time without changing the original event identity. */
  public InteractionEvent withDwellMillis(long millis) {
    return new InteractionEvent(getId(), ownerKey, type, productId, recommendationRequestId,
        millis, occurredAt, receivedAt, fromBackend, fingerprint);
  }

  /**
   * Tính dấu vân tay từ các trường do bên gửi quyết định; dùng chung khi so sánh sự kiện gửi lại.
   */
  public static String fingerprintOf(
      String ownerKey,
      EventType type,
      String productId,
      String recommendationRequestId,
      Long dwellMillis,
      Instant occurredAt) {
    return Fingerprint.of(
        ownerKey,
        type.name(),
        productId,
        recommendationRequestId,
        dwellMillis == null ? null : dwellMillis.toString(),
        occurredAt.toString());
  }

  /**
   * Trả khóa chủ sở hữu.
   */
  public String getOwnerKey() {
    return ownerKey;
  }

  /**
   * Trả loại hành vi.
   */
  public EventType getType() {
    return type;
  }

  /**
   * Trả ID sản phẩm.
   */
  public String getProductId() {
    return productId;
  }

  /**
   * Trả ID lượt gợi ý liên quan, có thể null.
   */
  public String getRecommendationRequestId() {
    return recommendationRequestId;
  }

  /**
   * Trả thời gian xem, có thể null.
   */
  public Long getDwellMillis() {
    return dwellMillis;
  }

  /**
   * Trả thời điểm xảy ra hành vi.
   */
  public Instant getOccurredAt() {
    return occurredAt;
  }

  /**
   * Trả thời điểm backend nhận sự kiện.
   */
  public Instant getReceivedAt() {
    return receivedAt;
  }

  /**
   * Cho biết sự kiện do backend tự ghi.
   */
  public boolean isFromBackend() {
    return fromBackend;
  }

  /**
   * Trả dấu vân tay nội dung.
   */
  public String getFingerprint() {
    return fingerprint;
  }
}

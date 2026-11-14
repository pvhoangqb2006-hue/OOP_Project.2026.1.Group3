package group3.domain.profile;

import group3.domain.cart.Cart;
import group3.domain.common.BaseEntity;
import group3.shared.exception.ConflictException;
import group3.shared.validation.Guard;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;

/**
 * Hồ sơ của khách chưa đăng nhập, nhận diện bằng profile_token lưu trong cookie. Chỉ lưu bản băm của token;
 * giỏ hàng ẩn danh nằm trong hồ sơ và được gộp vào tài khoản khi khách đăng nhập.
 */
public final class VisitorProfile extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Hồ sơ không được dùng tiếp sau 30 ngày không hoạt động.
  public static final Duration LIFETIME = Duration.ofDays(30);

  // Bản băm SHA-256 của profile_token; token gốc chỉ nằm ở trình duyệt.
  private final String tokenHash;
  // Thời điểm tạo hồ sơ.
  private final Instant createdAt;
  // Lần gần nhất hồ sơ được dùng, quyết định hạn sử dụng.
  private Instant lastSeenAt;
  // ID tài khoản đã nhận dữ liệu của hồ sơ, null khi còn ẩn danh.
  private String mergedInto;
  // Giỏ hàng của khách ẩn danh.
  private final Cart cart = new Cart();

  /**
   * Tạo hồ sơ ẩn danh mới từ bản băm token và thời điểm hiện tại.
   */
  public VisitorProfile(String tokenHash, Instant now) {
    super();
    this.tokenHash = Guard.notBlank(tokenHash, "Profile token");
    this.createdAt = Guard.notNull(now, "Thời điểm");
    this.lastSeenAt = now;
  }

  /**
   * Hồ sơ dùng được khi chưa gộp vào tài khoản và chưa quá thời gian không hoạt động.
   */
  public boolean isUsable(Instant now) {
    return mergedInto == null && now.isBefore(lastSeenAt.plus(LIFETIME));
  }

  /**
   * So khớp bản băm token theo thời gian hằng để không lộ thông tin qua thời gian so sánh.
   */
  public boolean matchesToken(String hash) {
    return hash != null
        && MessageDigest.isEqual(
            tokenHash.getBytes(StandardCharsets.UTF_8), hash.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Gia hạn hồ sơ khi khách quay lại.
   */
  public void touch(Instant now) {
    if (now.isAfter(lastSeenAt)) lastSeenAt = now;
  }

  /**
   * Đánh dấu hồ sơ đã chuyển dữ liệu sang tài khoản; sau đó token cũ không còn dùng được.
   */
  public void markMerged(String userId) {
    if (mergedInto != null) throw new ConflictException("PROFILE_ALREADY_MERGED");
    mergedInto = Guard.notBlank(userId, "User");
  }

  /**
   * Trả giỏ hàng ẩn danh.
   */
  public Cart getCart() {
    return cart;
  }

  /**
   * Trả thời điểm tạo.
   */
  public Instant getCreatedAt() {
    return createdAt;
  }

  /**
   * Trả thời điểm hoạt động gần nhất.
   */
  public Instant getLastSeenAt() {
    return lastSeenAt;
  }

  /**
   * Trả ID tài khoản đã nhận dữ liệu, null nếu hồ sơ còn ẩn danh.
   */
  public String getMergedInto() {
    return mergedInto;
  }
}

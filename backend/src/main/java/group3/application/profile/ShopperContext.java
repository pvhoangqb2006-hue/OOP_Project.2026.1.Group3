package group3.application.profile;

import group3.application.port.persistence.Repository;
import group3.application.port.security.CurrentIdentity;
import group3.application.port.security.CurrentProfile;
import group3.application.security.AccessPolicy;
import group3.domain.account.Customer;
import group3.domain.account.User;
import group3.domain.profile.VisitorProfile;
import group3.shared.exception.AccessDeniedException;
import java.time.Clock;
import java.util.Optional;

/**
 * Xác định người mua của yêu cầu hiện tại. Danh tính đã xác thực luôn được ưu tiên; khi chưa đăng nhập mới dùng
 * hồ sơ ẩn danh mà phiên đang giữ. Phải được gọi bên trong giao dịch.
 */
public final class ShopperContext {
  // Nguồn ID người đã xác thực.
  private final CurrentIdentity identity;
  // Nguồn ID hồ sơ ẩn danh của phiên.
  private final CurrentProfile profile;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;
  // Repository lưu hồ sơ ẩn danh.
  private final Repository<VisitorProfile> profiles;
  // Nguồn thời gian để kiểm tra hạn hồ sơ.
  private final Clock clock;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ShopperContext(
      CurrentIdentity identity,
      CurrentProfile profile,
      AccessPolicy access,
      Repository<VisitorProfile> profiles,
      Clock clock) {
    this.identity = identity;
    this.profile = profile;
    this.access = access;
    this.profiles = profiles;
    this.clock = clock;
  }

  /**
   * Trả người mua hiện tại; tài khoản đã đăng nhập phải là khách hàng, khách ẩn danh phải có hồ sơ còn hạn.
   */
  public Shopper current() {
    if (identity.userId() != null) return Shopper.of(access.customer());
    return anonymous().orElseThrow(() -> new AccessDeniedException("AUTHENTICATION_REQUIRED"));
  }

  /**
   * Trả người mua nếu xác định được; nhân viên hoặc khách chưa có phiên nhận Optional rỗng.
   */
  public Optional<Shopper> optional() {
    if (identity.userId() != null) {
      User user = access.user();
      return user instanceof Customer customer ? Optional.of(Shopper.of(customer)) : Optional.empty();
    }
    return anonymous();
  }

  /** Kiểm tra chủ sở hữu, kể cả lượt gợi ý đã được tạo trước khi hồ sơ gộp vào tài khoản. */
  public boolean ownsProfileData(String owner, String originalOwner) {
    if (originalOwner == null || originalOwner.equals(owner)) return true;
    String prefix = Shopper.profileKey("");
    if (!originalOwner.startsWith(prefix)) return false;
    return profiles.findById(originalOwner.substring(prefix.length()))
        .map(VisitorProfile::getMergedInto)
        .map(Shopper::userKey)
        .filter(owner::equals)
        .isPresent();
  }

  /**
   * Tìm hồ sơ ẩn danh của phiên khi hồ sơ còn dùng được.
   */
  private Optional<Shopper> anonymous() {
    String id = profile.profileId();
    if (id == null) return Optional.empty();
    return profiles.findById(id).filter(p -> p.isUsable(clock.instant())).map(Shopper::anonymous);
  }
}

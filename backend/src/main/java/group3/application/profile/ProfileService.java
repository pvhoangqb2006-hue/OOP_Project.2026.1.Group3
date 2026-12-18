package group3.application.profile;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Customer;
import group3.domain.account.User;
import group3.domain.profile.VisitorProfile;
import group3.domain.tracking.BehaviorProfile;
import group3.domain.wishlist.Wishlist;
import group3.shared.crypto.Fingerprint;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.Optional;

/**
 * Quản lý hồ sơ ẩn danh: cấp profile_token mới, khôi phục hồ sơ từ token và gộp giỏ, danh sách yêu thích cùng
 * hồ sơ hành vi vào tài khoản khi khách đăng nhập.
 */
public final class ProfileService {
  // Độ dài token ngẫu nhiên tính bằng byte.
  private static final int TOKEN_BYTES = 32;
  // Bộ sinh số ngẫu nhiên an toàn cho token.
  private static final SecureRandom RANDOM = new SecureRandom();

  /**
   * Hồ sơ vừa cấp cùng token gốc; token chỉ được gửi cho trình duyệt qua cookie và không được lưu.
   *
   * @param profileId ID hồ sơ.
   * @param token Token gốc để đặt vào cookie.
   */
  public record IssuedProfile(String profileId, String token) {}

  // Repository lưu hồ sơ ẩn danh.
  private final Repository<VisitorProfile> profiles;
  // Repository lưu danh sách yêu thích.
  private final Repository<Wishlist> wishlists;
  // Repository lưu hồ sơ hành vi.
  private final Repository<BehaviorProfile> behaviors;
  // Repository lưu tài khoản.
  private final Repository<User> users;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ProfileService(
      Repository<VisitorProfile> profiles,
      Repository<Wishlist> wishlists,
      Repository<BehaviorProfile> behaviors,
      Repository<User> users,
      UnitOfWork tx,
      AccessPolicy access,
      Clock clock) {
    this.profiles = profiles;
    this.wishlists = wishlists;
    this.behaviors = behaviors;
    this.users = users;
    this.tx = tx;
    this.access = access;
    this.clock = clock;
  }

  /**
   * Tạo hồ sơ ẩn danh mới với token ngẫu nhiên 256 bit; chỉ bản băm của token được lưu.
   */
  public IssuedProfile startProfile() {
    byte[] bytes = new byte[TOKEN_BYTES];
    RANDOM.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    VisitorProfile profile = new VisitorProfile(hash(token), clock.instant());
    tx.run(() -> profiles.insert(profile));
    return new IssuedProfile(profile.getId(), token);
  }

  /**
   * Tìm hồ sơ còn dùng được theo token và gia hạn hồ sơ; token sai, quá dài hoặc đã gộp trả Optional rỗng.
   */
  public Optional<String> resumeProfile(String token) {
    if (token == null || token.isBlank() || token.length() > 128) return Optional.empty();
    String hash = hash(token);
    return tx.write(
        () ->
            profiles.findAll().stream()
                .filter(p -> p.matchesToken(hash) && p.isUsable(clock.instant()))
                .findFirst()
                .map(
                    p -> {
                      p.touch(clock.instant());
                      profiles.save(p);
                      return p.getId();
                    }));
  }

  /**
   * Kiểm tra hồ sơ theo ID còn dùng được.
   */
  public boolean isUsable(String profileId) {
    if (profileId == null) return false;
    return tx.catalogRead(
        () -> profiles.findById(profileId).filter(p -> p.isUsable(clock.instant())).isPresent());
  }

  /**
   * Gộp dữ liệu của hồ sơ ẩn danh vào tài khoản vừa đăng nhập. Chỉ khách hàng nhận giỏ, danh sách yêu thích và
   * hồ sơ hành vi; với nhân viên, hồ sơ chỉ bị đóng để dữ liệu ẩn danh không bị gắn nhầm.
   */
  public void mergeIntoCurrentUser(String profileId) {
    if (profileId == null) return;
    tx.run(
        () -> {
          User user = access.user();
          VisitorProfile profile = profiles.findById(profileId).orElse(null);
          if (profile == null || !profile.isUsable(clock.instant())) return;
          if (user instanceof Customer customer) {
            customer.getCart().mergeFrom(profile.getCart());
            users.save(customer);
            mergeWishlist(profileId, customer.getId());
            mergeBehavior(profileId, customer.getId());
          }
          profile.markMerged(user.getId());
          profiles.save(profile);
        });
  }

  /**
   * Chuyển danh sách yêu thích ẩn danh sang tài khoản rồi xóa bản ẩn danh.
   */
  private void mergeWishlist(String profileId, String userId) {
    wishlists
        .findById(Shopper.profileKey(profileId))
        .ifPresent(
            source -> {
              Optional<Wishlist> existing = wishlists.findById(Shopper.userKey(userId));
              Wishlist target = existing.orElseGet(() -> new Wishlist(Shopper.userKey(userId)));
              target.mergeFrom(source);
              if (existing.isPresent()) wishlists.save(target);
              else wishlists.insert(target);
              wishlists.delete(source);
            });
  }

  /**
   * Cộng hồ sơ hành vi ẩn danh vào hồ sơ của tài khoản rồi xóa bản ẩn danh.
   */
  private void mergeBehavior(String profileId, String userId) {
    behaviors
        .findById(Shopper.profileKey(profileId))
        .ifPresent(
            source -> {
              Optional<BehaviorProfile> existing = behaviors.findById(Shopper.userKey(userId));
              BehaviorProfile target =
                  existing.orElseGet(() -> new BehaviorProfile(Shopper.userKey(userId)));
              target.mergeFrom(source);
              if (existing.isPresent()) behaviors.save(target);
              else behaviors.insert(target);
              behaviors.delete(source);
            });
  }

  /**
   * Băm token kèm tiền tố riêng để giá trị lưu trữ không dùng lại được cho mục đích khác.
   */
  private static String hash(String token) {
    return Fingerprint.of("profile-token", token);
  }
}

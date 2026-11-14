package group3.application.profile;

import group3.domain.account.Customer;
import group3.domain.cart.Cart;
import group3.domain.profile.VisitorProfile;

/**
 * Người đang mua sắm trong yêu cầu hiện tại: khách hàng đã đăng nhập hoặc hồ sơ ẩn danh. Chỉ một trong hai
 * thành phần khác null.
 *
 * @param customer Khách hàng đã đăng nhập, null với khách ẩn danh.
 * @param profile Hồ sơ ẩn danh, null khi khách đã đăng nhập.
 */
public record Shopper(Customer customer, VisitorProfile profile) {
  /**
   * Bắt buộc có đúng một chủ sở hữu.
   */
  public Shopper {
    if ((customer == null) == (profile == null))
      throw new IllegalArgumentException("Shopper requires exactly one owner");
  }

  /**
   * Tạo người mua là khách hàng đã đăng nhập.
   */
  public static Shopper of(Customer customer) {
    return new Shopper(customer, null);
  }

  /**
   * Tạo người mua là khách ẩn danh.
   */
  public static Shopper anonymous(VisitorProfile profile) {
    return new Shopper(null, profile);
  }

  /**
   * Kiểm tra người mua chưa đăng nhập.
   */
  public boolean isAnonymous() {
    return customer == null;
  }

  /**
   * Khóa chủ sở hữu dùng cho giỏ, danh sách yêu thích, sự kiện và hồ sơ hành vi.
   */
  public String ownerKey() {
    return customer != null ? userKey(customer.getId()) : profileKey(profile.getId());
  }

  /**
   * Trả giỏ hàng của người mua.
   */
  public Cart cart() {
    return customer != null ? customer.getCart() : profile.getCart();
  }

  /**
   * Tạo khóa chủ sở hữu cho ID tài khoản.
   */
  public static String userKey(String userId) {
    return "user:" + userId;
  }

  /**
   * Tạo khóa chủ sở hữu cho ID hồ sơ ẩn danh.
   */
  public static String profileKey(String profileId) {
    return "profile:" + profileId;
  }
}

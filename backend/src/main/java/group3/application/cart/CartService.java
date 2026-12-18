package group3.application.cart;

import group3.application.idempotency.IdempotencyService;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.profile.Shopper;
import group3.application.profile.ShopperContext;
import group3.application.tracking.TrackingService;
import group3.domain.account.User;
import group3.domain.cart.Cart;
import group3.domain.cart.CartItem;
import group3.domain.cart.PriceQuote;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductVariant;
import group3.domain.profile.VisitorProfile;
import group3.domain.tracking.EventType;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/**
 * Dịch vụ giỏ hàng của người mua hiện tại: khách hàng đã đăng nhập hoặc khách ẩn danh có hồ sơ. Phát hành báo
 * giá cho khách hàng, kiểm tra revision và khóa chống xử lý trùng khi sửa giỏ, ghi sự kiện thêm/bỏ khỏi giỏ.
 */
public final class CartService {
  // Repository lưu tài khoản.
  private final Repository<User> users;
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Repository lưu báo giá giỏ hàng.
  private final Repository<PriceQuote> quotes;
  // Repository lưu hồ sơ ẩn danh chứa giỏ của khách chưa đăng nhập.
  private final Repository<VisitorProfile> profiles;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Xác định người mua của yêu cầu hiện tại.
  private final ShopperContext shoppers;
  // Dịch vụ chống thực thi yêu cầu trùng.
  private final IdempotencyService idempotency;
  // Dịch vụ ghi sự kiện hành vi.
  private final TrackingService tracking;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public CartService(
      Repository<User> users,
      Repository<Product> products,
      Repository<PriceQuote> quotes,
      Repository<VisitorProfile> profiles,
      UnitOfWork tx,
      ShopperContext shoppers,
      IdempotencyService idempotency,
      TrackingService tracking,
      Clock clock) {
    this.users = users;
    this.products = products;
    this.quotes = quotes;
    this.profiles = profiles;
    this.tx = tx;
    this.shoppers = shoppers;
    this.idempotency = idempotency;
    this.tracking = tracking;
    this.clock = clock;
  }

  /**
   * Đọc giỏ của người mua hiện tại.
   */
  public Cart viewCart() {
    return tx.catalogRead(() -> tx.snapshot(shoppers.current().cart()));
  }

  /**
   * Gói giỏ và báo giá được lấy trong cùng một giao dịch.
   *
   * @param cart Giỏ của người mua.
   * @param quote Báo giá vừa tạo cho giỏ, null với khách ẩn danh.
   */
  public record QuotedCart(Cart cart, PriceQuote quote) {}

  /**
   * Lấy giỏ và tạo báo giá có hiệu lực 10 phút cho khách hàng; khách ẩn danh chỉ nhận giỏ vì phải đăng nhập
   * trước khi đặt hàng.
   */
  public QuotedCart quotedCart() {
    return tx.write(
        () -> {
          Shopper shopper = shoppers.current();
          if (shopper.isAnonymous()) return new QuotedCart(shopper.cart(), null);
          PriceQuote quote = newQuote(shopper);
          return new QuotedCart(shopper.cart(), quote);
        });
  }

  /**
   * Tạo và lưu báo giá 10 phút cho giỏ của khách hàng đã đăng nhập.
   */
  public PriceQuote quote() {
    return tx.write(
        () -> {
          Shopper shopper = shoppers.current();
          if (shopper.isAnonymous()) throw new AccessDeniedException("AUTHENTICATION_REQUIRED");
          return newQuote(shopper);
        });
  }

  /**
   * Đặt số lượng SKU sau khi kiểm tra revision; cùng khóa và nội dung được trả lại kết quả cũ.
   */
  public Cart setQuantity(String sku, int quantity, long revision, String key) {
    return tx.write(
        () -> {
          Shopper shopper = shoppers.current();
          return idempotency.execute(
              shopper.ownerKey(),
              "cart.put",
              key,
              Fingerprint.of(sku, "" + quantity, "" + revision),
              () -> {
                Cart cart = shopper.cart();
                checkRevision(cart, revision);
                ProductVariant variant = variant(sku);
                int before =
                    cart.getItems().stream()
                        .filter(i -> i.getVariant().equals(variant))
                        .mapToInt(CartItem::getQuantity)
                        .findFirst()
                        .orElse(0);
                if (before > 0) cart.updateQuantity(variant, quantity);
                else cart.add(variant, quantity);
                persist(shopper);
                if (quantity > before)
                  tracking.recordBackendEvent(
                      shopper.ownerKey(),
                      EventType.ADD_TO_CART,
                      variant.getProduct(),
                      UUID.randomUUID().toString());
                return cart;
              });
        });
  }

  /**
   * Xóa SKU sau khi kiểm tra revision và khóa chống xử lý trùng; lưu giỏ qua chủ sở hữu.
   */
  public Cart removeFromCart(String sku, long revision, String key) {
    return tx.write(
        () -> {
          Shopper shopper = shoppers.current();
          return idempotency.execute(
              shopper.ownerKey(),
              "cart.delete",
              key,
              Fingerprint.of(sku, "" + revision),
              () -> {
                Cart cart = shopper.cart();
                checkRevision(cart, revision);
                cart.getItems().stream()
                    .filter(i -> i.getVariant().getId().equals(sku))
                    .findFirst()
                    .ifPresent(
                        i -> {
                          ProductVariant variant = i.getVariant();
                          cart.remove(variant);
                          tracking.recordBackendEvent(
                              shopper.ownerKey(),
                              EventType.REMOVE_FROM_CART,
                              variant.getProduct(),
                              UUID.randomUUID().toString());
                        });
                persist(shopper);
                return cart;
              });
        });
  }

  /**
   * Tạo báo giá 10 phút cho khách hàng và lưu lại.
   */
  private PriceQuote newQuote(Shopper shopper) {
    PriceQuote quote =
        new PriceQuote(shopper.customer(), clock.instant().plus(Duration.ofMinutes(10)));
    quotes.insert(quote);
    return quote;
  }

  /**
   * Lưu giỏ qua tài khoản hoặc hồ sơ ẩn danh đang sở hữu giỏ.
   */
  private void persist(Shopper shopper) {
    if (shopper.isAnonymous()) profiles.save(shopper.profile());
    else users.save(shopper.customer());
  }

  /**
   * Báo xung đột nếu client gửi phiên bản giỏ không còn hiện hành.
   */
  private void checkRevision(Cart cart, long expected) {
    if (cart.getRevision() != expected) throw new ConflictException("CART_REVISION_MISMATCH");
  }

  /**
   * Tìm SKU trong toàn bộ biến thể sản phẩm hoặc báo không tìm thấy.
   */
  private ProductVariant variant(String id) {
    return products.findAll().stream()
        .flatMap(p -> p.getVariants().stream())
        .filter(v -> v.getId().equals(id))
        .findFirst()
        .orElseThrow(() -> new NotFoundException("RESOURCE_NOT_FOUND"));
  }
}

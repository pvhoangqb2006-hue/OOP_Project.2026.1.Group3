package group3.application.cart;

import group3.application.idempotency.IdempotencyService;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Customer;
import group3.domain.account.User;
import group3.domain.cart.Cart;
import group3.domain.cart.PriceQuote;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductVariant;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import java.time.Clock;
import java.time.Duration;

/**
 * Dịch vụ giỏ hàng của khách hàng hiện tại, phát hành báo giá và kiểm tra revision cùng khóa chống xử lý
 * trùng khi sửa giỏ.
 */
public final class CartService {
  // Repository lưu tài khoản.
  private final Repository<User> users;
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Repository lưu báo giá giỏ hàng.
  private final Repository<PriceQuote> quotes;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;
  // Dịch vụ chống thực thi yêu cầu trùng.
  private final IdempotencyService idempotency;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public CartService(
      Repository<User> users,
      Repository<Product> products,
      Repository<PriceQuote> quotes,
      UnitOfWork tx,
      AccessPolicy access,
      IdempotencyService idempotency,
      Clock clock) {
    this.users = users;
    this.products = products;
    this.quotes = quotes;
    this.tx = tx;
    this.access = access;
    this.idempotency = idempotency;
    this.clock = clock;
  }

  /**
   * Đọc giỏ của khách hàng đang xác thực.
   */
  public Cart viewCart() {
    return tx.read(() -> access.customer().getCart());
  }

  /**
   * Gói giỏ và báo giá được lấy trong cùng một giao dịch.
   *
   * @param cart Giỏ của khách hàng.
   * @param quote Báo giá vừa tạo cho giỏ.
   */
  public record QuotedCart(Cart cart, PriceQuote quote) {}

  /**
   * Lấy giỏ và tạo báo giá có hiệu lực 10 phút trong cùng giao dịch.
   */
  public QuotedCart quotedCart() {
    return tx.write(
        () -> {
          Customer user = access.customer();
          PriceQuote quote = new PriceQuote(user, clock.instant().plus(Duration.ofMinutes(10)));
          quotes.insert(quote);
          return new QuotedCart(user.getCart(), quote);
        });
  }

  /**
   * Tạo và lưu báo giá 10 phút cho giỏ hiện tại.
   */
  public PriceQuote quote() {
    return tx.write(
        () -> {
          Customer user = access.customer();
          PriceQuote quote = new PriceQuote(user, clock.instant().plus(Duration.ofMinutes(10)));
          quotes.insert(quote);
          return quote;
        });
  }

  /**
   * Đặt số lượng SKU sau khi kiểm tra revision; cùng khóa và nội dung được trả lại kết quả cũ.
   */
  public Cart setQuantity(String sku, int quantity, long revision, String key) {
    return tx.write(
        () -> {
          Customer user = access.customer();
          return idempotency.execute(
              user.getId(),
              "cart.put",
              key,
              Fingerprint.of(sku, "" + quantity, "" + revision),
              () -> {
                checkRevision(user.getCart(), revision);
                ProductVariant variant = variant(sku);
                boolean exists =
                    user.getCart().getItems().stream()
                        .anyMatch(i -> i.getVariant().equals(variant));
                if (exists) user.getCart().updateQuantity(variant, quantity);
                else user.getCart().add(variant, quantity);
                users.save(user);
                return user.getCart();
              });
        });
  }

  /**
   * Xóa SKU sau khi kiểm tra revision và khóa chống xử lý trùng; lưu giỏ qua tài khoản chủ sở hữu.
   */
  public Cart removeFromCart(String sku, long revision, String key) {
    return tx.write(
        () -> {
          Customer user = access.customer();
          return idempotency.execute(
              user.getId(),
              "cart.delete",
              key,
              Fingerprint.of(sku, "" + revision),
              () -> {
                checkRevision(user.getCart(), revision);
                user.getCart().getItems().stream()
                    .filter(i -> i.getVariant().getId().equals(sku))
                    .findFirst()
                    .ifPresent(i -> user.getCart().remove(i.getVariant()));
                users.save(user);
                return user.getCart();
              });
        });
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

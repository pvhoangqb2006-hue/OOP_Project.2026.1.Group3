package group3.application.wishlist;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.profile.Shopper;
import group3.application.profile.ShopperContext;
import group3.application.tracking.TrackingService;
import group3.domain.catalog.Product;
import group3.domain.tracking.EventType;
import group3.domain.wishlist.Wishlist;
import group3.shared.exception.NotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dịch vụ danh sách yêu thích cho khách đã đăng nhập hoặc khách ẩn danh có hồ sơ. Thêm sản phẩm ghi kèm sự
 * kiện FAVORITE; chỉ sản phẩm đang bán được hiển thị.
 */
public final class WishlistService {
  // Repository lưu danh sách yêu thích.
  private final Repository<Wishlist> wishlists;
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Xác định người mua của yêu cầu hiện tại.
  private final ShopperContext shoppers;
  // Dịch vụ ghi sự kiện hành vi.
  private final TrackingService tracking;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public WishlistService(
      Repository<Wishlist> wishlists,
      Repository<Product> products,
      UnitOfWork tx,
      ShopperContext shoppers,
      TrackingService tracking,
      Clock clock) {
    this.wishlists = wishlists;
    this.products = products;
    this.tx = tx;
    this.shoppers = shoppers;
    this.tracking = tracking;
    this.clock = clock;
  }

  /**
   * Trả các sản phẩm yêu thích còn đang bán, mới thêm trước.
   */
  public List<Product> viewWishlist() {
    return tx.catalogRead(
        () ->
            wishlists
                .findById(shoppers.current().ownerKey())
                .map(
                    list ->
                        list.getItems().stream()
                            .map(item -> products.findById(item.productId()))
                            .flatMap(Optional::stream)
                            .filter(Product::isOnSale)
                            .map(tx::snapshot)
                            .toList())
                .orElse(List.of()));
  }

  /**
   * Thêm sản phẩm đang bán vào danh sách; trả false nếu sản phẩm đã có sẵn.
   */
  public boolean addToWishlist(String productId) {
    return tx.write(
        () -> {
          Shopper shopper = shoppers.current();
          Product product =
              products
                  .findById(productId)
                  .filter(Product::isOnSale)
                  .orElseThrow(() -> new NotFoundException("RESOURCE_NOT_FOUND"));
          Optional<Wishlist> existing = wishlists.findById(shopper.ownerKey());
          Wishlist list = existing.orElseGet(() -> new Wishlist(shopper.ownerKey()));
          if (!list.add(product.getId(), clock.instant())) return false;
          if (existing.isPresent()) wishlists.save(list);
          else wishlists.insert(list);
          tracking.recordBackendEvent(
              shopper.ownerKey(), EventType.FAVORITE, product, UUID.randomUUID().toString());
          return true;
        });
  }

  /**
   * Bỏ sản phẩm khỏi danh sách; trả false nếu sản phẩm không có trong danh sách.
   */
  public boolean removeFromWishlist(String productId) {
    return tx.write(
        () -> {
          Optional<Wishlist> list = wishlists.findById(shoppers.current().ownerKey());
          if (list.isEmpty() || !list.get().remove(productId)) return false;
          wishlists.save(list.get());
          return true;
        });
  }
}

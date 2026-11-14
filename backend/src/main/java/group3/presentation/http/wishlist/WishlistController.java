package group3.presentation.http.wishlist;

import group3.application.wishlist.WishlistService;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.common.PageResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API danh sách yêu thích cho khách đã đăng nhập hoặc khách ẩn danh đã khởi tạo phiên. Thêm và bỏ là
 * thao tác lặp lại an toàn.
 */
@RestController
@RequestMapping("/api/v1/favorites")
public final class WishlistController {
  // Dịch vụ danh sách yêu thích.
  private final WishlistService wishlists;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public WishlistController(WishlistService wishlists) {
    this.wishlists = wishlists;
  }

  /**
   * Trả các sản phẩm yêu thích còn đang bán.
   */
  @GetMapping
  public PageResponse<ArticleSummaryResponse> list() {
    return new PageResponse<>(
        wishlists.viewWishlist().stream().map(ArticleSummaryResponse::of).toList(), null);
  }

  /**
   * Thêm sản phẩm vào danh sách; gọi lại khi đã có cũng trả HTTP 204.
   */
  @PostMapping("/{articleId}")
  public ResponseEntity<Void> add(@PathVariable String articleId) {
    wishlists.addToWishlist(articleId);
    return ResponseEntity.noContent().build();
  }

  /**
   * Bỏ sản phẩm khỏi danh sách; gọi lại khi đã bỏ cũng trả HTTP 204.
   */
  @DeleteMapping("/{articleId}")
  public ResponseEntity<Void> remove(@PathVariable String articleId) {
    wishlists.removeFromWishlist(articleId);
    return ResponseEntity.noContent().build();
  }
}

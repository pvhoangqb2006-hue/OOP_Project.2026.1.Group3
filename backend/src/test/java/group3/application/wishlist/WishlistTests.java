package group3.application.wishlist;

import group3.support.fixture.BackendFixture;
import group3.domain.catalog.Product;
import group3.domain.tracking.EventType;
import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.NotFoundException;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Danh sách yêu thích cho khách hàng và khách ẩn danh, gộp khi đăng nhập. */
class WishlistTests {
  @Test
  void addListRemoveAndRecordFavoriteEvent() {
    var f = new BackendFixture();
    String second = f.addProduct("Second", "Brand B");
    assertTrue(f.wishlists.addToWishlist(f.product));
    assertFalse(f.wishlists.addToWishlist(f.product));
    f.clock.advance(java.time.Duration.ofSeconds(1));
    assertTrue(f.wishlists.addToWishlist(second));
    assertEquals(
        List.of(second, f.product),
        f.wishlists.viewWishlist().stream().map(Product::getId).toList());
    assertThrows(NotFoundException.class, () -> f.wishlists.addToWishlist("missing"));
    assertTrue(f.wishlists.removeFromWishlist(second));
    assertFalse(f.wishlists.removeFromWishlist(second));
    assertEquals(List.of(f.product), f.wishlists.viewWishlist().stream().map(Product::getId).toList());
    var favorites =
        f.tx.read(
            () ->
                f.events.findAll().stream()
                    .filter(e -> e.getType() == EventType.FAVORITE)
                    .count());
    assertEquals(2L, favorites);
    var behavior = f.tx.read(() -> f.behaviors.getById("user:" + f.customer));
    assertEquals(List.of(second, f.product), behavior.getRecentProducts());
  }

  @Test
  void anonymousWishlistMergesIntoAccountWithoutDuplicates() {
    var f = new BackendFixture();
    String second = f.addProduct("Second", "Brand B");
    f.wishlists.addToWishlist(f.product);
    f.identity.remove();
    assertThrows(AccessDeniedException.class, f.wishlists::viewWishlist);
    var issued = f.profileService.startProfile();
    f.profile.set(issued.profileId());
    f.wishlists.addToWishlist(f.product);
    f.wishlists.addToWishlist(second);
    assertEquals(2, f.wishlists.viewWishlist().size());
    f.identity.set(f.customer);
    f.profileService.mergeIntoCurrentUser(issued.profileId());
    f.profile.remove();
    assertEquals(2, f.wishlists.viewWishlist().size());
    assertTrue(f.tx.read(() -> f.wishlistRows.findById("profile:" + issued.profileId()).isEmpty()));
    f.identity.set(f.manager);
    var remove = f.management.removeProduct(second);
    f.approvals.approve(remove.getId());
    f.identity.set(f.customer);
    assertEquals(List.of(f.product), f.wishlists.viewWishlist().stream().map(Product::getId).toList());
  }
}

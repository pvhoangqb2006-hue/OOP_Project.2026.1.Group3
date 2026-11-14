package group3.application.profile;

import group3.support.fixture.BackendFixture;
import group3.shared.exception.AccessDeniedException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Hồ sơ ẩn danh: cấp và khôi phục token, giỏ ẩn danh và gộp vào tài khoản khi đăng nhập. */
class AnonymousProfileTests {
  @Test
  void tokenResumesProfileButWrongExpiredOrMergedTokensDoNot() {
    var f = new BackendFixture();
    var issued = f.profileService.startProfile();
    assertEquals(issued.profileId(), f.profileService.resumeProfile(issued.token()).orElseThrow());
    assertTrue(f.profileService.resumeProfile("not-a-token").isEmpty());
    assertTrue(f.profileService.resumeProfile(null).isEmpty());
    assertTrue(f.profileService.resumeProfile("x".repeat(200)).isEmpty());
    f.clock.advance(Duration.ofDays(31));
    assertTrue(f.profileService.resumeProfile(issued.token()).isEmpty());
    assertFalse(f.profileService.isUsable(issued.profileId()));
    var second = f.profileService.startProfile();
    f.identity.set(f.customer);
    f.profileService.mergeIntoCurrentUser(second.profileId());
    assertTrue(f.profileService.resumeProfile(second.token()).isEmpty());
  }

  @Test
  void anonymousCartIsMergedIntoCustomerCartAtLogin() {
    var f = new BackendFixture();
    f.identity.remove();
    assertThrows(AccessDeniedException.class, f.carts::viewCart);
    var issued = f.profileService.startProfile();
    f.profile.set(issued.profileId());
    var anonymous = f.carts.viewCart();
    var quoted = f.carts.quotedCart();
    assertNull(quoted.quote());
    f.carts.setQuantity(f.sku, 3, anonymous.getRevision(), UUID.randomUUID().toString());
    assertEquals(3, f.carts.viewCart().getTotalQuantity());
    assertThrows(AccessDeniedException.class, f.carts::quote);
    f.identity.set(f.customer);
    f.cart(2);
    f.profileService.mergeIntoCurrentUser(issued.profileId());
    f.profile.remove();
    assertEquals(5, f.carts.viewCart().getTotalQuantity());
    assertNotNull(f.carts.quotedCart().quote());
    f.identity.remove();
    f.profile.set(issued.profileId());
    assertThrows(AccessDeniedException.class, f.carts::viewCart);
  }

  @Test
  void mergeCapsQuantityByStockAndStaffLoginOnlyClosesProfile() {
    var f = new BackendFixture();
    f.identity.remove();
    var issued = f.profileService.startProfile();
    f.profile.set(issued.profileId());
    f.carts.setQuantity(f.sku, 8, f.carts.viewCart().getRevision(), UUID.randomUUID().toString());
    f.identity.set(f.customer);
    f.cart(5);
    f.profileService.mergeIntoCurrentUser(issued.profileId());
    assertEquals(10, f.carts.viewCart().getTotalQuantity());
    f.identity.remove();
    var staffProfile = f.profileService.startProfile();
    f.profile.set(staffProfile.profileId());
    f.carts.setQuantity(f.sku, 1, f.carts.viewCart().getRevision(), UUID.randomUUID().toString());
    f.identity.set(f.staff);
    f.profileService.mergeIntoCurrentUser(staffProfile.profileId());
    assertFalse(f.profileService.isUsable(staffProfile.profileId()));
    assertThrows(AccessDeniedException.class, f.carts::viewCart);
  }
}

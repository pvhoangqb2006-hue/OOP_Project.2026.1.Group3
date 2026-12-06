package group3.frontend.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import group3.frontend.api.dto.AuthDtos.SessionResponse;
import group3.frontend.api.dto.AuthDtos.User;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CommerceDtos.Cart;
import group3.frontend.api.dto.CommerceDtos.CartItem;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import group3.frontend.api.dto.Money;
import group3.frontend.ui.components.UiHelpers;
import java.util.List;
import org.junit.jupiter.api.Test;

class AppStateTest {
  @Test
  void transitionsBetweenGuestCustomerAndManagerSessions() {
    AppState state = new AppState();

    state.applySession(new SessionResponse("s1", "c1", false, "guest-1"), null);
    assertFalse(state.isAuthenticated());
    assertEquals("guest-1", state.profileId());
    assertEquals("Guest session", state.displayIdentity());
    assertFalse(state.isStaffOrManager());

    User manager =
        new User("u-mgr", "manager@example.test", "Demo manager", "0901000001", "MANAGER", "ACTIVE");
    state.applyLogin(manager);
    assertTrue(state.isAuthenticated());
    assertNull(state.profileId());
    assertEquals("Demo manager", state.displayIdentity());
    assertTrue(state.isStaffOrManager());
    assertTrue(state.isManager());

    state.applyGuestSession(new SessionResponse("s2", "c2", false, "guest-2"));
    assertFalse(state.isAuthenticated());
    assertNull(state.currentUser());
    assertEquals("guest-2", state.profileId());
  }

  @Test
  void tracksNestedBusyTasksWithoutFlicker() {
    AppState state = new AppState();
    state.beginTask("Task 1");
    state.beginTask("Task 2");
    assertTrue(state.isBusy());

    state.endTask(null);
    assertTrue(state.isBusy());

    state.endTask("Done");
    assertFalse(state.isBusy());
    assertEquals("Done", state.statusMessage());
  }

  @Test
  void validatesEmailPhoneAndPasswordAgainstBackendRules() {
    assertNull(UiHelpers.validateEmail("user@example.test"));
    assertNotNull(UiHelpers.validateEmail("not-an-email"));

    assertNull(UiHelpers.validatePhone("0901000003"));
    assertNotNull(UiHelpers.validatePhone("901000003"));
    assertNotNull(UiHelpers.validatePhone("0901000"));

    assertNull(UiHelpers.validatePassword("123456"));
    assertNotNull(UiHelpers.validatePassword("12345"));
  }

  @Test
  void tracksCartItemCountAndFavorites() {
    AppState state = new AppState();
    Money price = new Money("149000.00", "VND");
    Cart cart =
        new Cart(
            "c-1",
            "2",
            List.of(
                new CartItem("sku-1", "a-1", "Shirt", 2, price, new Money("298000.00", "VND"), true),
                new CartItem("sku-2", "a-2", "Jacket", 1, price, price, true)),
            new Money("447000.00", "VND"),
            "VND",
            null,
            null);
    state.applyCart(new CartSnapshot(cart, "\"2\""));
    assertEquals(3, state.cartItemCount());

    state.applyFavorites(
        List.of(new ArticleSummary("a-1", "Shirt", null, price, "FROM", "IN_STOCK", true)));
    assertTrue(state.isFavorite("a-1"));
    assertEquals(1, state.favoriteCount());

    state.markFavorite("a-2", true);
    assertEquals(2, state.favoriteCount());
    state.markFavorite("a-1", false);
    assertFalse(state.isFavorite("a-1"));
    assertEquals(1, state.favoriteCount());
  }
}

package group3.frontend.state;

import group3.frontend.api.dto.AuthDtos.SessionResponse;
import group3.frontend.api.dto.AuthDtos.User;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CommerceDtos.Cart;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableSet;

public final class AppState {
  private final ReadOnlyBooleanWrapper authenticated = new ReadOnlyBooleanWrapper(false);
  private final ReadOnlyObjectWrapper<User> currentUser = new ReadOnlyObjectWrapper<>(null);
  private final ReadOnlyStringWrapper profileId = new ReadOnlyStringWrapper(null);
  private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper(false);
  private final ReadOnlyStringWrapper statusMessage =
      new ReadOnlyStringWrapper("Connecting to the store…");
  private final ReadOnlyStringWrapper errorMessage = new ReadOnlyStringWrapper(null);

  private final ReadOnlyObjectWrapper<CartSnapshot> cartSnapshot =
      new ReadOnlyObjectWrapper<>(null);
  private final ReadOnlyIntegerWrapper cartItemCount = new ReadOnlyIntegerWrapper(0);
  private final ObservableSet<String> favoriteIds =
      FXCollections.observableSet(new LinkedHashSet<>());
  private final ReadOnlyIntegerWrapper favoriteCount = new ReadOnlyIntegerWrapper(0);

  private int activeTasks;
  private boolean pendingCheckoutAfterAuth;

  public ReadOnlyBooleanProperty authenticatedProperty() {
    return authenticated.getReadOnlyProperty();
  }

  public boolean isAuthenticated() {
    return authenticated.get();
  }

  public ReadOnlyObjectProperty<User> currentUserProperty() {
    return currentUser.getReadOnlyProperty();
  }

  public User currentUser() {
    return currentUser.get();
  }

  public ReadOnlyStringProperty profileIdProperty() {
    return profileId.getReadOnlyProperty();
  }

  public String profileId() {
    return profileId.get();
  }

  public ReadOnlyBooleanProperty busyProperty() {
    return busy.getReadOnlyProperty();
  }

  public boolean isBusy() {
    return busy.get();
  }

  public ReadOnlyStringProperty statusMessageProperty() {
    return statusMessage.getReadOnlyProperty();
  }

  public String statusMessage() {
    return statusMessage.get();
  }

  public ReadOnlyStringProperty errorMessageProperty() {
    return errorMessage.getReadOnlyProperty();
  }

  public String errorMessage() {
    return errorMessage.get();
  }

  public ReadOnlyObjectProperty<CartSnapshot> cartSnapshotProperty() {
    return cartSnapshot.getReadOnlyProperty();
  }

  public CartSnapshot cartSnapshot() {
    return cartSnapshot.get();
  }

  public Cart currentCart() {
    CartSnapshot snapshot = cartSnapshot.get();
    return snapshot == null ? null : snapshot.cart();
  }

  public ReadOnlyIntegerProperty cartItemCountProperty() {
    return cartItemCount.getReadOnlyProperty();
  }

  public int cartItemCount() {
    return cartItemCount.get();
  }

  public ObservableSet<String> favoriteIds() {
    return favoriteIds;
  }

  public ReadOnlyIntegerProperty favoriteCountProperty() {
    return favoriteCount.getReadOnlyProperty();
  }

  public int favoriteCount() {
    return favoriteCount.get();
  }

  public boolean isFavorite(String articleId) {
    return articleId != null && favoriteIds.contains(articleId);
  }

  public boolean isStaffOrManager() {
    User user = currentUser.get();
    return user != null && user.isStaffOrManager();
  }

  public boolean isManager() {
    User user = currentUser.get();
    return user != null && user.isManager();
  }

  public boolean isPendingCheckoutAfterAuth() {
    return pendingCheckoutAfterAuth;
  }

  public void setPendingCheckoutAfterAuth(boolean pending) {
    this.pendingCheckoutAfterAuth = pending;
  }

  public String displayIdentity() {
    User user = currentUser.get();
    if (!authenticated.get() || user == null) {
      return "Guest session";
    }
    if (user.fullName() != null && !user.fullName().isBlank()) {
      return user.fullName();
    }
    return user.email();
  }

  public void applySession(SessionResponse session, User user) {
    if (session != null && session.authenticated() && user != null) {
      authenticated.set(true);
      currentUser.set(user);
      profileId.set(null);
    } else {
      authenticated.set(false);
      currentUser.set(null);
      profileId.set(session == null ? null : session.profileId());
    }
  }

  public void applyLogin(User user) {
    authenticated.set(user != null);
    currentUser.set(user);
    profileId.set(null);
    clearError();
  }

  public void applyUpdatedUser(User user) {
    if (user != null) {
      currentUser.set(user);
    }
  }

  public void applyGuestSession(SessionResponse session) {
    authenticated.set(false);
    currentUser.set(null);
    profileId.set(session == null ? null : session.profileId());
    pendingCheckoutAfterAuth = false;
  }

  public void applyCart(CartSnapshot snapshot) {
    cartSnapshot.set(snapshot);
    cartItemCount.set(
        snapshot == null || snapshot.cart() == null ? 0 : snapshot.cart().totalQuantity());
  }

  public void clearCart() {
    applyCart(null);
  }

  public void applyFavorites(Collection<ArticleSummary> items) {
    Set<String> ids = new LinkedHashSet<>();
    if (items != null) {
      for (ArticleSummary item : items) {
        if (item != null && item.articleId() != null) {
          ids.add(item.articleId());
        }
      }
    }
    favoriteIds.retainAll(ids);
    favoriteIds.addAll(ids);
    favoriteCount.set(favoriteIds.size());
  }

  public void markFavorite(String articleId, boolean favorite) {
    if (articleId == null || articleId.isBlank()) {
      return;
    }
    if (favorite) {
      favoriteIds.add(articleId);
    } else {
      favoriteIds.remove(articleId);
    }
    favoriteCount.set(favoriteIds.size());
  }

  public void beginTask(String message) {
    activeTasks++;
    busy.set(true);
    clearError();
    if (message != null && !message.isBlank()) {
      statusMessage.set(message);
    }
  }

  public void endTask(String message) {
    activeTasks = Math.max(0, activeTasks - 1);
    busy.set(activeTasks > 0);
    if (message != null && !message.isBlank()) {
      statusMessage.set(message);
    }
  }

  public void setStatus(String message) {
    statusMessage.set(message);
  }

  public void setError(String message) {
    errorMessage.set(message);
  }

  public void clearError() {
    errorMessage.set(null);
  }
}

package group3.frontend.ui;

import group3.frontend.api.AuthApi;
import group3.frontend.api.CatalogApi;
import group3.frontend.api.CommerceApi;
import group3.frontend.api.EngagementApi;
import group3.frontend.api.dto.AuthDtos.SessionResponse;
import group3.frontend.api.dto.AuthDtos.User;
import group3.frontend.api.dto.CatalogDtos.ArticlePage;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.CatalogPage;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.api.dto.CatalogDtos.CategoryPage;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import group3.frontend.domain.catalog.CatalogTaxonomyRegistry;
import group3.frontend.domain.catalog.StoreDepartment;
import group3.frontend.domain.recommendation.RecommendationStrategy;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.tracking.EventTracker;
import group3.frontend.ui.account.LoginDialog;
import group3.frontend.ui.account.ProfileView;
import group3.frontend.ui.account.RegisterDialog;
import group3.frontend.ui.commerce.CartView;
import group3.frontend.ui.commerce.CheckoutView;
import group3.frontend.ui.commerce.FavoritesView;
import group3.frontend.ui.commerce.OrdersView;
import group3.frontend.ui.components.MegaMenuBar;
import group3.frontend.ui.components.UiHelpers;
import group3.frontend.ui.storefront.ProductDetailView;
import group3.frontend.ui.storefront.StorefrontView;
import java.util.List;
import java.util.Objects;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public final class MainShell extends BorderPane {
  private static final int INITIAL_PAGE_SIZE = 12;

  private enum ActiveView {
    SHOP,
    DETAIL,
    FAVORITES,
    CART,
    CHECKOUT,
    ORDERS,
    ACCOUNT,
    LOGIN,
    REGISTER
  }

  private final AuthApi authApi;
  private final CatalogApi catalogApi;
  private final CommerceApi commerceApi;
  private final EngagementApi engagementApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final EventTracker tracker;
  private final CatalogTaxonomyRegistry taxonomyRegistry = new CatalogTaxonomyRegistry();

  private final StackPane centerHost = new StackPane();
  private final StackPane pageHolder = new StackPane();
  private final MegaMenuBar megaMenuBar;

  private final StorefrontView storefrontView;
  private final FavoritesView favoritesView;
  private final CartView cartView;
  private final CheckoutView checkoutView;
  private final OrdersView ordersView;
  private final ProfileView profileView;

  private final Button favoritesNavButton = new Button("♡");
  private final Button cartNavButton = new Button("Bag");
  private final Button ordersNavButton = new Button("Orders");
  private final Button accountNavButton = new Button("Account");
  private final Label adminRoleChip = new Label();

  private final HBox guestControls = new HBox(10);
  private final HBox userControls = new HBox(10);
  private final Label identityLabel = new Label();

  private final TextField searchField = new TextField();
  private final Button reloadButton = new Button("↻");

  private final HBox errorBanner = new HBox(10);
  private final Label errorBannerLabel = new Label();

  private ActiveView activeView = ActiveView.SHOP;
  private ProductDetailView activeDetailView;

  public MainShell(
      AuthApi authApi,
      CatalogApi catalogApi,
      CommerceApi commerceApi,
      EngagementApi engagementApi,
      AppState state,
      ApiTaskRunner tasks,
      EventTracker tracker) {
    this.authApi = Objects.requireNonNull(authApi, "authApi");
    this.catalogApi = Objects.requireNonNull(catalogApi, "catalogApi");
    this.commerceApi = Objects.requireNonNull(commerceApi, "commerceApi");
    this.engagementApi = Objects.requireNonNull(engagementApi, "engagementApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.tracker = Objects.requireNonNull(tracker, "tracker");

    this.megaMenuBar = new MegaMenuBar(taxonomyRegistry, this::applyMegaMenuFilter);
    this.storefrontView = new StorefrontView(
        taxonomyRegistry,
        catalogApi,
        state,
        tasks,
        tracker,
        this::openArticle,
        this::toggleFavorite);
    this.favoritesView = new FavoritesView(
        engagementApi,
        state,
        tasks,
        article -> openArticle(article, null),
        this::toggleFavorite,
        this::showShop);
    this.cartView = new CartView(
        commerceApi,
        catalogApi,
        state,
        tasks,
        tracker,
        articleId -> openArticleById(articleId, null),
        this::openArticle,
        this::toggleFavorite,
        this::startCheckout,
        this::showShop);
    this.checkoutView = new CheckoutView(
        commerceApi, state, tasks, this::showCart, this::showOrders, this::showShop);
    this.ordersView = new OrdersView(
        commerceApi,
        state,
        tasks,
        articleId -> openArticleById(articleId, null),
        this::showShop);
    this.profileView = new ProfileView(authApi, state, tasks, this::signOut);

    getStyleClass().add("page");
    setTop(buildHeader());

    StackPane.setAlignment(megaMenuBar.dropdownPanel(), Pos.TOP_CENTER);
    centerHost.getChildren().addAll(pageHolder, megaMenuBar.dropdownPanel());
    setCenter(centerHost);
    setCenterPage(storefrontView);

    bindState();
    updateNavStyles();
  }

  public void bootstrap() {
    tracker.reset();
    tasks.run(
        "Connecting to the store…",
        () -> {
          SessionResponse session = authApi.bootstrapSession();
          User user = session.authenticated() ? authApi.getMyProfile() : null;
          CatalogPage page = catalogApi.listArticles(CatalogFilter.empty(), null, INITIAL_PAGE_SIZE);
          CategoryPage categories = catalogApi.listCategories();
          CartSnapshot cart = fetchCartOrNull();
          ArticlePage favorites = fetchFavoritesOrNull();
          return new InitialStoreData(
              session,
              user,
              page,
              categories == null || categories.items() == null ? List.of() : categories.items(),
              cart,
              favorites == null || favorites.items() == null ? List.of() : favorites.items());
        },
        data -> {
          state.applySession(data.session(), data.user());
          state.applyCart(data.cart());
          state.applyFavorites(data.favorites());
          megaMenuBar.setCategories(data.categories());
          storefrontView.displayInitialData(data.catalog(), data.categories());
        });
  }

  public void onWindowClose() {
    flushActiveDetailView();
  }

  private VBox buildHeader() {
    Label promoLabel = new Label("Complimentary delivery for members · Easy online returns");
    promoLabel.getStyleClass().add("utility-text");

    ordersNavButton.getStyleClass().add("utility-link");
    ordersNavButton.setOnAction(event -> showOrders());

    accountNavButton.getStyleClass().add("utility-link");
    accountNavButton.setOnAction(event -> showAccount());

    adminRoleChip.getStyleClass().add("role-badge");
    adminRoleChip.setVisible(false);
    adminRoleChip.setManaged(false);

    Button signInButton = new Button("Sign in");
    signInButton.getStyleClass().add("utility-link");
    signInButton.disableProperty().bind(state.busyProperty());
    signInButton.setOnAction(
        event -> {
          state.setPendingCheckoutAfterAuth(false);
          showLogin();
        });

    Label divider = new Label("|");
    divider.getStyleClass().add("utility-text");

    Button registerButton = new Button("Join us");
    registerButton.getStyleClass().add("utility-link");
    registerButton.disableProperty().bind(state.busyProperty());
    registerButton.setOnAction(
        event -> {
          state.setPendingCheckoutAfterAuth(false);
          showRegister();
        });

    guestControls.getChildren().addAll(signInButton, divider, registerButton);
    guestControls.setAlignment(Pos.CENTER_RIGHT);

    identityLabel.getStyleClass().add("utility-link");
    identityLabel.setOnMouseClicked(event -> showAccount());
    Button signOutButton = new Button("Sign out");
    signOutButton.getStyleClass().add("utility-link");
    signOutButton.disableProperty().bind(state.busyProperty());
    signOutButton.setOnAction(event -> signOut());

    userControls
        .getChildren()
        .addAll(ordersNavButton, accountNavButton, adminRoleChip, identityLabel, signOutButton);
    userControls.setAlignment(Pos.CENTER_RIGHT);

    HBox utilityBar = new HBox(12, promoLabel, UiHelpers.spacer(), guestControls, userControls);
    utilityBar.getStyleClass().add("utility-bar");
    utilityBar.setAlignment(Pos.CENTER_LEFT);
    utilityBar.setPadding(new Insets(6, 38, 6, 38));

    Label brand = new Label("FASHION STORE");
    brand.getStyleClass().add("brand");
    brand.setOnMouseClicked(
        event -> {
          megaMenuBar.hideDropdown();
          searchField.clear();
          showShop();
          storefrontView.resetToHomepage();
        });

    searchField.setPromptText("Search…");
    searchField.getStyleClass().add("search-pill");
    searchField.setPrefWidth(200);
    searchField.setOnAction(event -> runSearch());

    reloadButton.getStyleClass().add("icon-header-button");
    reloadButton.disableProperty().bind(state.busyProperty());
    reloadButton.setOnAction(event -> bootstrap());

    favoritesNavButton.getStyleClass().add("icon-header-button");
    favoritesNavButton.setOnAction(event -> showFavorites());

    cartNavButton.getStyleClass().add("icon-header-button");
    cartNavButton.setOnAction(event -> showCart());

    HBox rightActions =
        new HBox(6, searchField, reloadButton, favoritesNavButton, cartNavButton);
    rightActions.setAlignment(Pos.CENTER_RIGHT);

    HBox mainNavBar =
        new HBox(18, brand, UiHelpers.spacer(), megaMenuBar.navBar(), UiHelpers.spacer(), rightActions);
    mainNavBar.getStyleClass().add("main-nav-bar");
    mainNavBar.setAlignment(Pos.CENTER_LEFT);
    mainNavBar.setPadding(new Insets(12, 38, 12, 38));

    errorBannerLabel.getStyleClass().add("error-banner-text");
    errorBannerLabel.setWrapText(true);
    Button dismissError = new Button("Dismiss");
    dismissError.getStyleClass().add("quiet-button");
    dismissError.setOnAction(event -> state.clearError());
    errorBanner.getChildren().addAll(errorBannerLabel, UiHelpers.spacer(), dismissError);
    errorBanner.setAlignment(Pos.CENTER_LEFT);
    errorBanner.getStyleClass().add("error-banner");
    errorBanner.setVisible(false);
    errorBanner.setManaged(false);
    VBox.setMargin(errorBanner, new Insets(8, 38, 4, 38));

    VBox header = new VBox(utilityBar, mainNavBar, new Separator(), errorBanner);
    header.getStyleClass().add("header");
    return header;
  }

  private void bindState() {
    state
        .errorMessageProperty()
        .addListener(
            (obs, oldError, newError) -> {
              boolean hasError = newError != null && !newError.isBlank();
              errorBannerLabel.setText(hasError ? newError : "");
              errorBanner.setVisible(hasError);
              errorBanner.setManaged(hasError);
            });

    state.authenticatedProperty().addListener((obs, oldVal, newVal) -> syncAuthControls());
    state.currentUserProperty().addListener((obs, oldVal, newVal) -> syncAuthControls());
    state
        .cartItemCountProperty()
        .addListener((obs, oldVal, count) -> updateCartBadge(count.intValue()));
    state
        .favoriteCountProperty()
        .addListener((obs, oldVal, count) -> updateFavoritesBadge(count.intValue()));

    syncAuthControls();
    updateCartBadge(state.cartItemCount());
    updateFavoritesBadge(state.favoriteCount());
  }

  private void syncAuthControls() {
    boolean authenticated = state.isAuthenticated();
    User user = state.currentUser();
    boolean isCustomer = authenticated && user != null && !user.isStaffOrManager();

    guestControls.setVisible(!authenticated);
    guestControls.setManaged(!authenticated);
    userControls.setVisible(authenticated);
    userControls.setManaged(authenticated);
    ordersNavButton.setVisible(isCustomer);
    ordersNavButton.setManaged(isCustomer);
    accountNavButton.setVisible(authenticated);
    accountNavButton.setManaged(authenticated);

    if (authenticated && user != null) {
      identityLabel.setText(state.displayIdentity() + " · " + user.displayRole());
      boolean admin = user.isStaffOrManager();
      adminRoleChip.setText(user.isManager() ? "Manager" : "Staff");
      adminRoleChip.setVisible(admin);
      adminRoleChip.setManaged(admin);
    } else {
      identityLabel.setText("");
      adminRoleChip.setVisible(false);
      adminRoleChip.setManaged(false);
      if (activeView == ActiveView.ACCOUNT
          || activeView == ActiveView.CHECKOUT
          || activeView == ActiveView.ORDERS) {
        showShop();
      }
    }
  }

  private void updateCartBadge(int count) {
    cartNavButton.setText(count > 0 ? "Bag (" + count + ")" : "Bag");
  }

  private void updateFavoritesBadge(int count) {
    favoritesNavButton.setText(count > 0 ? "♡ (" + count + ")" : "♡");
  }

  private void flushActiveDetailView() {
    if (activeDetailView != null) {
      activeDetailView.flushViewEvent();
      activeDetailView = null;
    }
  }

  private void setCenterPage(Node node) {
    megaMenuBar.hideDropdown();
    pageHolder.getChildren().setAll(node);
  }

  private void showShop() {
    flushActiveDetailView();
    activeView = ActiveView.SHOP;
    setCenterPage(storefrontView);
    updateNavStyles();
  }

  private void showFavorites() {
    flushActiveDetailView();
    activeView = ActiveView.FAVORITES;
    setCenterPage(favoritesView);
    updateNavStyles();
    favoritesView.refresh();
  }

  private void showCart() {
    flushActiveDetailView();
    activeView = ActiveView.CART;
    setCenterPage(cartView);
    updateNavStyles();
    cartView.refresh();
  }

  private void startCheckout() {
    if (!state.isAuthenticated()) {
      state.setPendingCheckoutAfterAuth(true);
      showLogin();
      return;
    }
    showCheckout();
  }

  private void showCheckout() {
    flushActiveDetailView();
    activeView = ActiveView.CHECKOUT;
    setCenterPage(checkoutView);
    updateNavStyles();
    checkoutView.openAndLoadQuote();
  }

  private void showOrders() {
    if (!state.isAuthenticated()) {
      showLogin();
      return;
    }
    flushActiveDetailView();
    activeView = ActiveView.ORDERS;
    setCenterPage(ordersView);
    updateNavStyles();
    ordersView.openOrders();
  }

  private void showAccount() {
    if (!state.isAuthenticated()) {
      state.setPendingCheckoutAfterAuth(false);
      showLogin();
      return;
    }
    flushActiveDetailView();
    activeView = ActiveView.ACCOUNT;
    setCenterPage(profileView);
    updateNavStyles();
    profileView.refreshFromServer();
  }

  private void showLogin() {
    flushActiveDetailView();
    activeView = ActiveView.LOGIN;
    LoginDialog loginView = new LoginDialog(
        authApi,
        state,
        tasks,
        this::afterAuthentication,
        this::showRegister,
        () -> {
          state.setPendingCheckoutAfterAuth(false);
          showShop();
        });
    setCenterPage(loginView);
    updateNavStyles();
    loginView.focusInitialField();
  }

  private void showRegister() {
    flushActiveDetailView();
    activeView = ActiveView.REGISTER;
    RegisterDialog registerView = new RegisterDialog(
        authApi,
        state,
        tasks,
        this::afterAuthentication,
        this::showLogin,
        () -> {
          state.setPendingCheckoutAfterAuth(false);
          showShop();
        });
    setCenterPage(registerView);
    updateNavStyles();
    registerView.focusInitialField();
  }

  private void applyMegaMenuFilter(String title, CatalogFilter filter) {
    showShop();
    if (filter.query() == null || filter.query().isBlank()) {
      searchField.clear();
    }
    storefrontView.applyExternalFilter(title, filter);
  }

  private void selectCategoryFromDetail(Category category) {
    if (category == null) {
      showShop();
      return;
    }
    applyMegaMenuFilter(
        category.name(),
        new CatalogFilter("", category.categoryId(), null, null, null, null, null, null));
  }

  private void selectDepartmentFromDetail(StoreDepartment department) {
    if (department == null) {
      showShop();
      return;
    }
    applyMegaMenuFilter(
        department.displayName(),
        department.defaultFilter(storefrontView.currentCategories()));
  }

  private void openArticle(ArticleSummary article, String recommendationRequestId) {
    if (article != null && article.articleId() != null) {
      tracker.trackClick(article.articleId(), recommendationRequestId);
      openArticleById(article.articleId(), recommendationRequestId);
    }
  }

  private void openArticleById(String articleId, String recommendationRequestId) {
    tasks.run(
        "Loading product details…",
        () -> catalogApi.getArticle(articleId),
        detail -> {
          flushActiveDetailView();
          activeView = ActiveView.DETAIL;
          activeDetailView = new ProductDetailView(
              detail,
              recommendationRequestId,
              taxonomyRegistry,
              RecommendationStrategy.defaultProductDetailStrategies(),
              catalogApi,
              commerceApi,
              state,
              tasks,
              tracker,
              this::showShop,
              this::showCart,
              this::openArticle,
              this::toggleFavorite,
              this::selectDepartmentFromDetail,
              this::selectCategoryFromDetail);
          setCenterPage(activeDetailView);
          updateNavStyles();
        });
  }

  private void toggleFavorite(ArticleSummary article) {
    if (article == null || article.articleId() == null) {
      return;
    }
    String articleId = article.articleId();
    boolean currentlySaved = state.isFavorite(articleId);
    tasks.runSilent(
        () -> {
          if (currentlySaved) {
            engagementApi.removeFavorite(articleId);
          } else {
            engagementApi.addFavorite(articleId);
          }
          return !currentlySaved;
        },
        nowSaved -> state.markFavorite(articleId, nowSaved),
        exception -> state.setError(tasks.describeError(exception)));
  }

  private void updateNavStyles() {
    favoritesNavButton.getStyleClass().remove("icon-header-button-active");
    cartNavButton.getStyleClass().remove("icon-header-button-active");
    ordersNavButton.getStyleClass().remove("utility-link-active");
    accountNavButton.getStyleClass().remove("utility-link-active");

    switch (activeView) {
      case FAVORITES -> favoritesNavButton.getStyleClass().add("icon-header-button-active");
      case CART, CHECKOUT -> cartNavButton.getStyleClass().add("icon-header-button-active");
      case ORDERS -> ordersNavButton.getStyleClass().add("utility-link-active");
      case ACCOUNT -> accountNavButton.getStyleClass().add("utility-link-active");
      default -> {
      }
    }
  }

  private void runSearch() {
    showShop();
    storefrontView.search(searchField.getText());
  }

  private void afterAuthentication() {
    tracker.reset();
    boolean goCheckout = state.isPendingCheckoutAfterAuth();
    state.setPendingCheckoutAfterAuth(false);
    tasks.runSilent(
        () -> {
          CartSnapshot cart = fetchCartOrNull();
          ArticlePage favorites = fetchFavoritesOrNull();
          return new ShopperSync(
              cart, favorites == null || favorites.items() == null ? List.of() : favorites.items());
        },
        sync -> {
          state.applyCart(sync.cart());
          state.applyFavorites(sync.favorites());
          storefrontView.loadRecommendations();
          if (goCheckout && !state.isStaffOrManager()) {
            showCheckout();
          } else {
            showShop();
          }
        },
        ignored -> {
          storefrontView.loadRecommendations();
          if (goCheckout && !state.isStaffOrManager()) {
            showCheckout();
          } else {
            showShop();
          }
        });
  }

  private void signOut() {
    flushActiveDetailView();
    tasks.run(
        "Signing out…",
        () -> {
          SessionResponse guestSession = authApi.logoutAndStartGuestSession();
          CartSnapshot cart = fetchCartOrNull();
          ArticlePage favorites = fetchFavoritesOrNull();
          return new SignOutData(
              guestSession,
              cart,
              favorites == null || favorites.items() == null ? List.of() : favorites.items());
        },
        data -> {
          tracker.reset();
          state.applyGuestSession(data.session());
          state.applyCart(data.cart());
          state.applyFavorites(data.favorites());
          showShop();
          storefrontView.loadRecommendations();
        });
  }

  private CartSnapshot fetchCartOrNull() {
    try {
      return commerceApi.getCart();
    } catch (Exception ignored) {
      return null;
    }
  }

  private ArticlePage fetchFavoritesOrNull() {
    try {
      return engagementApi.listFavorites();
    } catch (Exception ignored) {
      return null;
    }
  }

  private record InitialStoreData(
      SessionResponse session,
      User user,
      CatalogPage catalog,
      List<Category> categories,
      CartSnapshot cart,
      List<ArticleSummary> favorites) {
  }

  private record ShopperSync(CartSnapshot cart, List<ArticleSummary> favorites) {
  }

  private record SignOutData(
      SessionResponse session, CartSnapshot cart, List<ArticleSummary> favorites) {
  }
}

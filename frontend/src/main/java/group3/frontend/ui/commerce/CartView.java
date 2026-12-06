package group3.frontend.ui.commerce;

import group3.frontend.api.ApiException;
import group3.frontend.api.CatalogApi;
import group3.frontend.api.CommerceApi;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.RecommendationItem;
import group3.frontend.api.dto.CatalogDtos.Recommendations;
import group3.frontend.api.dto.CommerceDtos.Cart;
import group3.frontend.api.dto.CommerceDtos.CartItem;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.tracking.EventTracker;
import group3.frontend.ui.components.ProductCard;
import group3.frontend.ui.components.UiHelpers;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public final class CartView extends ScrollPane {
  private final CommerceApi commerceApi;
  private final CatalogApi catalogApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final EventTracker tracker;
  private final Consumer<String> onOpenArticleId;
  private final BiConsumer<ArticleSummary, String> onOpenArticle;
  private final Consumer<ArticleSummary> onToggleFavorite;
  private final Runnable onProceedToCheckout;
  private final Runnable onBrowseShop;

  private final VBox linesContainer = new VBox(12);
  private final VBox emptyState = new VBox(12);
  private final VBox summaryCard = new VBox(12);
  private final Label totalValueLabel = new Label();
  private final Label summaryHintLabel = new Label();
  private final Label cartFeedbackLabel = new Label();
  private final Button checkoutButton = new Button("Proceed to checkout");

  private final VBox recommendationsSection = new VBox(10);
  private final FlowPane recommendationsGrid = new FlowPane(14, 14);

  public CartView(
      CommerceApi commerceApi,
      CatalogApi catalogApi,
      AppState state,
      ApiTaskRunner tasks,
      EventTracker tracker,
      Consumer<String> onOpenArticleId,
      BiConsumer<ArticleSummary, String> onOpenArticle,
      Consumer<ArticleSummary> onToggleFavorite,
      Runnable onProceedToCheckout,
      Runnable onBrowseShop) {
    this.commerceApi = Objects.requireNonNull(commerceApi, "commerceApi");
    this.catalogApi = Objects.requireNonNull(catalogApi, "catalogApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.tracker = Objects.requireNonNull(tracker, "tracker");
    this.onOpenArticleId = Objects.requireNonNull(onOpenArticleId, "onOpenArticleId");
    this.onOpenArticle = Objects.requireNonNull(onOpenArticle, "onOpenArticle");
    this.onToggleFavorite = Objects.requireNonNull(onToggleFavorite, "onToggleFavorite");
    this.onProceedToCheckout = Objects.requireNonNull(onProceedToCheckout, "onProceedToCheckout");
    this.onBrowseShop = Objects.requireNonNull(onBrowseShop, "onBrowseShop");

    Label heading = new Label("Your shopping cart");
    heading.getStyleClass().add("hero-title");
    Button refreshButton = new Button("Refresh");
    refreshButton.getStyleClass().add("quiet-button");
    refreshButton.disableProperty().bind(state.busyProperty());
    refreshButton.setOnAction(event -> refresh());

    HBox headerRow = new HBox(12, heading, UiHelpers.spacer(), refreshButton);
    headerRow.setAlignment(Pos.CENTER_LEFT);

    cartFeedbackLabel.getStyleClass().add("inline-error");
    cartFeedbackLabel.setWrapText(true);
    cartFeedbackLabel.setVisible(false);
    cartFeedbackLabel.setManaged(false);

    buildEmptyState();
    buildSummaryCard();

    Label recTitle = new Label("Complete the look");
    recTitle.getStyleClass().add("section-title");
    recommendationsSection.getChildren().addAll(recTitle, recommendationsGrid);
    recommendationsSection.setVisible(false);
    recommendationsSection.setManaged(false);

    VBox content =
        new VBox(
            22,
            headerRow,
            cartFeedbackLabel,
            emptyState,
            linesContainer,
            summaryCard,
            new Separator(),
            recommendationsSection);
    content.setPadding(new Insets(28, 38, 50, 38));

    setContent(content);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");

    viewportBoundsProperty()
        .addListener(
            (obs, oldBounds, bounds) -> {
              if (bounds != null && bounds.getWidth() > 120) {
                recommendationsGrid.setPrefWrapLength(Math.max(400, bounds.getWidth() - 80));
              }
            });
  }

  public void refresh() {
    hideFeedback();
    tasks.run(
        "Loading cart…",
        commerceApi::getCart,
        snapshot -> {
          state.applyCart(snapshot);
          render(snapshot);
          loadCartRecommendations();
        });
  }

  private void buildEmptyState() {
    Label title = new Label("Your cart is empty.");
    title.getStyleClass().add("section-subtitle");
    Label hint = new Label("Browse the collection and select a size to add pieces to your cart.");
    hint.getStyleClass().add("muted");
    Button browseButton = new Button("Shop the collection");
    browseButton.getStyleClass().add("primary-button");
    browseButton.setOnAction(event -> onBrowseShop.run());

    emptyState.getChildren().addAll(title, hint, browseButton);
    emptyState.getStyleClass().add("card");
    emptyState.setVisible(false);
    emptyState.setManaged(false);
  }

  private void buildSummaryCard() {
    Label totalHeading = new Label("Estimated total");
    totalHeading.getStyleClass().add("section-subtitle");
    totalValueLabel.getStyleClass().add("detail-price");
    HBox totalRow = new HBox(12, totalHeading, UiHelpers.spacer(), totalValueLabel);
    totalRow.setAlignment(Pos.CENTER_LEFT);

    summaryHintLabel.getStyleClass().add("muted");
    summaryHintLabel.setWrapText(true);

    checkoutButton.getStyleClass().add("primary-button");
    checkoutButton.setOnAction(event -> onProceedToCheckout.run());

    summaryCard.getChildren().addAll(totalRow, summaryHintLabel, new HBox(checkoutButton));
    summaryCard.getStyleClass().add("card");
    summaryCard.setMaxWidth(540);
    summaryCard.setVisible(false);
    summaryCard.setManaged(false);
  }

  private void render(CartSnapshot snapshot) {
    linesContainer.getChildren().clear();
    Cart cart = snapshot == null ? null : snapshot.cart();
    List<CartItem> lines = cart == null || cart.lines() == null ? List.of() : cart.lines();

    boolean empty = lines.isEmpty();
    emptyState.setVisible(empty);
    emptyState.setManaged(empty);
    summaryCard.setVisible(!empty);
    summaryCard.setManaged(!empty);

    if (empty) {
      return;
    }

    for (CartItem line : lines) {
      linesContainer.getChildren().add(buildLineCard(line));
    }

    totalValueLabel.setText(cart.total() == null ? "—" : cart.total().display());
    boolean blockedByStock = cart.hasUnpurchasableLines();
    if (blockedByStock) {
      summaryHintLabel.setText(
          "One or more items are no longer available. Remove them before checking out.");
      checkoutButton.setDisable(true);
    } else if (!state.isAuthenticated()) {
      summaryHintLabel.setText(
          "You are browsing as a guest. You will sign in or create an account at checkout, and your cart will merge automatically.");
      checkoutButton.setText("Sign in to checkout");
      checkoutButton.setDisable(false);
    } else {
      summaryHintLabel.setText(
          "Shipping fee and voucher discounts will be calculated at checkout.");
      checkoutButton.setText("Proceed to checkout");
      checkoutButton.setDisable(false);
    }
  }

  private HBox buildLineCard(CartItem line) {
    Button titleLink = new Button(UiHelpers.nonBlank(line.title(), line.skuId()));
    titleLink.getStyleClass().add("link-button");
    titleLink.setOnAction(event -> onOpenArticleId.accept(line.articleId()));

    Label unitPrice =
        new Label(
            (line.unitPrice() == null ? "—" : line.unitPrice().display()) + " each");
    unitPrice.getStyleClass().add("muted");

    VBox details = new VBox(4, titleLink, unitPrice);
    if (!line.purchasable()) {
      Label unavailable = new Label("Currently unavailable — remove to continue");
      unavailable.getStyleClass().add("inline-error");
      details.getChildren().add(unavailable);
    }

    Button minus = new Button("−");
    minus.getStyleClass().add("qty-button");
    minus.disableProperty().bind(state.busyProperty());
    minus.setOnAction(
        event -> {
          if (line.quantity() <= 1) {
            removeLine(line.skuId());
          } else {
            updateLineQuantity(line.skuId(), line.quantity() - 1);
          }
        });

    Label qtyLabel = new Label(Integer.toString(line.quantity()));
    qtyLabel.getStyleClass().add("qty-value");

    Button plus = new Button("+");
    plus.getStyleClass().add("qty-button");
    plus.setDisable(line.quantity() >= 99 || !line.purchasable());
    plus.setOnAction(event -> updateLineQuantity(line.skuId(), line.quantity() + 1));

    HBox qtyControls = new HBox(6, minus, qtyLabel, plus);
    qtyControls.setAlignment(Pos.CENTER);

    Label lineTotal =
        new Label(line.lineTotal() == null ? "—" : line.lineTotal().display());
    lineTotal.getStyleClass().add("product-price");
    lineTotal.setMinWidth(100);
    lineTotal.setAlignment(Pos.CENTER_RIGHT);

    Button removeButton = new Button("Remove");
    removeButton.getStyleClass().add("danger-button");
    removeButton.disableProperty().bind(state.busyProperty());
    removeButton.setOnAction(event -> removeLine(line.skuId()));

    HBox row = new HBox(16, details, UiHelpers.spacer(), qtyControls, lineTotal, removeButton);
    row.setAlignment(Pos.CENTER_LEFT);
    row.getStyleClass().add("card");
    row.setMaxWidth(920);
    return row;
  }

  private void updateLineQuantity(String skuId, int quantity) {
    CartSnapshot current = state.cartSnapshot();
    if (current == null) {
      refresh();
      return;
    }
    hideFeedback();
    tasks.run(
        "Updating cart…",
        () ->
            commerceApi.setCartItemQuantity(
                skuId, quantity, current.ifMatchValue(), UUID.randomUUID().toString()),
        snapshot -> {
          state.applyCart(snapshot);
          render(snapshot);
          loadCartRecommendations();
        },
        this::handleCartMutationError);
  }

  private void removeLine(String skuId) {
    CartSnapshot current = state.cartSnapshot();
    if (current == null) {
      refresh();
      return;
    }
    hideFeedback();
    tasks.run(
        "Removing item…",
        () ->
            commerceApi.removeCartItem(
                skuId, current.ifMatchValue(), UUID.randomUUID().toString()),
        snapshot -> {
          state.applyCart(snapshot);
          render(snapshot);
          loadCartRecommendations();
        },
        this::handleCartMutationError);
  }

  private void handleCartMutationError(Exception exception) {
    if (exception instanceof ApiException apiEx && "CART_REVISION_MISMATCH".equals(apiEx.code())) {
      showFeedback("Your cart was updated elsewhere. Reloaded the latest cart for you.");
      refresh();
      return;
    }
    showFeedback(tasks.describeError(exception));
  }

  private void loadCartRecommendations() {
    tasks.runSilent(
        () -> catalogApi.getCartRecommendations(4),
        this::showRecommendations,
        ignored -> {
          recommendationsSection.setVisible(false);
          recommendationsSection.setManaged(false);
        });
  }

  private void showRecommendations(Recommendations recommendations) {
    recommendationsGrid.getChildren().clear();
    List<RecommendationItem> items =
        recommendations == null || recommendations.items() == null
            ? List.of()
            : recommendations.items();
    String requestId = recommendations == null ? null : recommendations.requestId();
    List<String> articleIds = new ArrayList<>();
    items.stream()
        .filter(item -> item != null && item.article() != null)
        .forEach(
            item -> {
              articleIds.add(item.article().articleId());
              recommendationsGrid
                  .getChildren()
                  .add(
                      ProductCard.recommendationCard(
                          item.article(),
                          item.reasonCode(),
                          state,
                          a -> onOpenArticle.accept(a, requestId),
                          onToggleFavorite));
            });
    tracker.trackImpressions("rec:CART", articleIds, requestId);
    boolean visible = !recommendationsGrid.getChildren().isEmpty();
    recommendationsSection.setVisible(visible);
    recommendationsSection.setManaged(visible);
  }

  private void showFeedback(String message) {
    cartFeedbackLabel.setText(message);
    cartFeedbackLabel.setVisible(true);
    cartFeedbackLabel.setManaged(true);
  }

  private void hideFeedback() {
    cartFeedbackLabel.setText("");
    cartFeedbackLabel.setVisible(false);
    cartFeedbackLabel.setManaged(false);
  }
}

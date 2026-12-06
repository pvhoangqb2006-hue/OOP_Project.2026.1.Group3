package group3.frontend.ui.storefront;

import group3.frontend.api.ApiException;
import group3.frontend.api.CatalogApi;
import group3.frontend.api.CommerceApi;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.ArticlePage;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.RecommendationItem;
import group3.frontend.api.dto.CatalogDtos.Recommendations;
import group3.frontend.api.dto.CatalogDtos.Sku;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.tracking.EventTracker;
import group3.frontend.ui.components.ProductCard;
import group3.frontend.ui.components.UiHelpers;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.collections.SetChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public final class ProductDetailView extends ScrollPane {
  private final CatalogApi catalogApi;
  private final CommerceApi commerceApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final EventTracker tracker;
  private final String sourceRecommendationRequestId;
  private final Runnable onBack;
  private final Runnable onOpenCart;
  private final BiConsumer<ArticleSummary, String> onOpenArticle;
  private final Consumer<ArticleSummary> onToggleFavorite;

  private final ArticleDetail detail;
  private final long openedAtMs = System.currentTimeMillis();
  private final AtomicBoolean viewEventFlushed = new AtomicBoolean(false);
  private final StackPane mainImageHolder = new StackPane();
  private final Label priceLabel = new Label();
  private final Label stockLabel = new Label();
  private final Label quantityLabel = new Label("1");
  private final Button minusButton = new Button("−");
  private final Button plusButton = new Button("+");
  private final Button addToCartButton = new Button("Add to cart");
  private final Button viewCartButton = new Button("View cart");
  private final Label actionFeedback = new Label();
  private final Button favoriteButton = new Button();

  private final VBox relatedSection = new VBox(10);
  private final FlowPane relatedGrid = new FlowPane(14, 14);
  private final VBox similarSection = new VBox(10);
  private final FlowPane similarGrid = new FlowPane(14, 14);

  private final List<Button> skuButtons = new ArrayList<>();
  private Sku selectedSku;
  private int quantity = 1;

  public ProductDetailView(
      ArticleDetail detail,
      String sourceRecommendationRequestId,
      CatalogApi catalogApi,
      CommerceApi commerceApi,
      AppState state,
      ApiTaskRunner tasks,
      EventTracker tracker,
      Runnable onBack,
      Runnable onOpenCart,
      BiConsumer<ArticleSummary, String> onOpenArticle,
      Consumer<ArticleSummary> onToggleFavorite) {
    this.detail = Objects.requireNonNull(detail, "detail");
    this.sourceRecommendationRequestId = sourceRecommendationRequestId;
    this.catalogApi = Objects.requireNonNull(catalogApi, "catalogApi");
    this.commerceApi = Objects.requireNonNull(commerceApi, "commerceApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.tracker = Objects.requireNonNull(tracker, "tracker");
    this.onBack = Objects.requireNonNull(onBack, "onBack");
    this.onOpenCart = Objects.requireNonNull(onOpenCart, "onOpenCart");
    this.onOpenArticle = Objects.requireNonNull(onOpenArticle, "onOpenArticle");
    this.onToggleFavorite = Objects.requireNonNull(onToggleFavorite, "onToggleFavorite");

    Button backButton = new Button("← Back to shop");
    backButton.getStyleClass().add("quiet-button");
    backButton.setOnAction(event -> onBack.run());

    HBox topBar = new HBox(backButton);
    topBar.setAlignment(Pos.CENTER_LEFT);

    VBox galleryColumn = buildGallery();
    VBox infoColumn = buildInfoColumn();
    HBox heroRow = new HBox(32, galleryColumn, infoColumn);
    heroRow.setAlignment(Pos.TOP_LEFT);

    Label relatedTitle = new Label("Related pieces");
    relatedTitle.getStyleClass().add("section-title");
    relatedSection.getChildren().addAll(relatedTitle, relatedGrid);
    relatedSection.setVisible(false);
    relatedSection.setManaged(false);

    Label similarTitle = new Label("Similar products");
    similarTitle.getStyleClass().add("section-title");
    similarSection.getChildren().addAll(similarTitle, similarGrid);
    similarSection.setVisible(false);
    similarSection.setManaged(false);

    VBox content = new VBox(26, topBar, heroRow, new Separator(), relatedSection, similarSection);
    content.setPadding(new Insets(24, 38, 50, 38));

    setContent(content);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");

    viewportBoundsProperty()
        .addListener(
            (obs, oldBounds, bounds) -> {
              if (bounds != null && bounds.getWidth() > 120) {
                double wrapWidth = Math.max(400, bounds.getWidth() - 80);
                relatedGrid.setPrefWrapLength(wrapWidth);
                similarGrid.setPrefWrapLength(wrapWidth);
              }
            });

    loadDiscoveryStrips();
  }

  public void flushViewEvent() {
    if (viewEventFlushed.compareAndSet(false, true)) {
      long dwellMs = Math.max(0L, System.currentTimeMillis() - openedAtMs);
      tracker.trackView(detail.articleId(), sourceRecommendationRequestId, dwellMs);
    }
  }

  private VBox buildGallery() {
    List<String> urls = collectImages();
    String initialUrl = urls.isEmpty() ? null : urls.getFirst();
    setMainImage(initialUrl);

    VBox gallery = new VBox(12, mainImageHolder);
    if (urls.size() > 1) {
      FlowPane thumbs = new FlowPane(8, 8);
      thumbs.setPrefWrapLength(380);
      for (String url : urls) {
        StackPane thumb = UiHelpers.productImageFrame(url, 68, 78);
        thumb.getStyleClass().add("gallery-thumb");
        thumb.setOnMouseClicked(event -> setMainImage(url));
        thumbs.getChildren().add(thumb);
      }
      gallery.getChildren().add(thumbs);
    }
    return gallery;
  }

  private void setMainImage(String url) {
    mainImageHolder.getChildren().setAll(UiHelpers.productImageFrame(url, 380, 440));
  }

  private List<String> collectImages() {
    LinkedHashSet<String> urls = new LinkedHashSet<>();
    if (detail.imageUrl() != null && !detail.imageUrl().isBlank()) {
      urls.add(detail.imageUrl());
    }
    if (detail.images() != null) {
      for (String image : detail.images()) {
        if (image != null && !image.isBlank()) {
          urls.add(image);
        }
      }
    }
    return new ArrayList<>(urls);
  }

  private VBox buildInfoColumn() {
    Label brand = new Label(UiHelpers.nonBlank(detail.brand(), "Fashion Store"));
    brand.getStyleClass().add("eyebrow");

    Label title = new Label(detail.title());
    title.getStyleClass().add("detail-title");

    priceLabel.setText(detail.price() == null ? "Price unavailable" : detail.price().display());
    priceLabel.getStyleClass().add("detail-price");

    Label category = new Label(detail.category() == null ? "" : "Category · " + detail.category().name());
    category.getStyleClass().add("muted");

    Label description = new Label(UiHelpers.nonBlank(detail.description(), "No product description available."));
    description.setWrapText(true);

    stockLabel.getStyleClass().add(detail.purchasable() ? "availability" : "muted");

    VBox skuSection = buildSkuSelector();

    minusButton.getStyleClass().add("qty-button");
    minusButton.setOnAction(event -> changeQuantity(-1));
    quantityLabel.getStyleClass().add("qty-value");
    plusButton.getStyleClass().add("qty-button");
    plusButton.setOnAction(event -> changeQuantity(1));

    HBox qtyBox = new HBox(8, new Label("Quantity"), minusButton, quantityLabel, plusButton);
    qtyBox.setAlignment(Pos.CENTER_LEFT);

    addToCartButton.getStyleClass().add("primary-button");
    addToCartButton.setOnAction(event -> addToCart());

    favoriteButton.getStyleClass().add("quiet-button");
    updateFavoriteButton();
    favoriteButton.setOnAction(event -> onToggleFavorite.accept(asSummary()));
    state
        .favoriteIds()
        .addListener((SetChangeListener<String>) change -> updateFavoriteButton());

    HBox primaryActions = new HBox(10, addToCartButton, favoriteButton);
    primaryActions.setAlignment(Pos.CENTER_LEFT);

    actionFeedback.setWrapText(true);
    actionFeedback.setVisible(false);
    actionFeedback.setManaged(false);

    viewCartButton.getStyleClass().add("link-button");
    viewCartButton.setVisible(false);
    viewCartButton.setManaged(false);
    viewCartButton.setOnAction(event -> onOpenCart.run());

    HBox feedbackRow = new HBox(10, actionFeedback, viewCartButton);
    feedbackRow.setAlignment(Pos.CENTER_LEFT);

    updateSelectionUi();

    VBox info = new VBox(
        14,
        brand,
        title,
        priceLabel,
        category,
        description,
        stockLabel,
        skuSection,
        qtyBox,
        primaryActions,
        feedbackRow);
    info.setPrefWidth(480);
    info.setMaxWidth(540);
    return info;
  }

  private VBox buildSkuSelector() {
    VBox section = new VBox(8);
    List<Sku> skus = detail.skus() == null ? List.of() : detail.skus();
    if (skus.isEmpty()) {
      Label noVariants = new Label("No variants currently listed.");
      noVariants.getStyleClass().add("muted");
      section.getChildren().add(noVariants);
      return section;
    }

    Label heading = new Label("Select size & color");
    heading.getStyleClass().add("section-subtitle");

    FlowPane chips = new FlowPane(8, 8);
    chips.setPrefWrapLength(460);
    for (Sku sku : skus) {
      String text = UiHelpers.nonBlank(sku.size(), "One size")
          + " · "
          + UiHelpers.nonBlank(sku.color(), "Standard");
      Button chip = new Button(text);
      chip.getStyleClass().add("sku-chip");
      boolean available = sku.availableQuantity() > 0 && "IN_STOCK".equalsIgnoreCase(sku.availability());
      chip.setDisable(!available);
      chip.setOnAction(event -> selectSku(sku, chip));
      skuButtons.add(chip);
      chips.getChildren().add(chip);
      if (selectedSku == null && available) {
        selectedSku = sku;
        chip.getStyleClass().add("sku-chip-selected");
      }
    }

    section.getChildren().addAll(heading, chips);
    return section;
  }

  private void selectSku(Sku sku, Button clickedChip) {
    selectedSku = sku;
    quantity = 1;
    for (Button chip : skuButtons) {
      chip.getStyleClass().remove("sku-chip-selected");
    }
    clickedChip.getStyleClass().add("sku-chip-selected");
    hideFeedback();
    updateSelectionUi();
  }

  private void changeQuantity(int delta) {
    int max = maxSelectableQuantity();
    quantity = Math.max(1, Math.min(max, quantity + delta));
    updateSelectionUi();
  }

  private int maxSelectableQuantity() {
    if (selectedSku == null) {
      return 1;
    }
    return Math.max(1, Math.min(99, selectedSku.availableQuantity()));
  }

  private void updateSelectionUi() {
    if (selectedSku != null) {
      if (selectedSku.price() != null) {
        priceLabel.setText(selectedSku.price().display());
      }
      stockLabel.setText(selectedSku.availableQuantity() + " available in this variant");
      stockLabel.getStyleClass().removeAll("availability", "muted");
      stockLabel.getStyleClass().add("availability");
    } else {
      stockLabel.setText(
          detail.purchasable() ? "Select an available variant" : "Currently unavailable");
      stockLabel.getStyleClass().removeAll("availability", "muted");
      stockLabel.getStyleClass().add("muted");
    }

    int max = maxSelectableQuantity();
    quantity = Math.max(1, Math.min(max, quantity));
    quantityLabel.setText(Integer.toString(quantity));
    minusButton.setDisable(selectedSku == null || quantity <= 1);
    plusButton.setDisable(selectedSku == null || quantity >= max);
    addToCartButton.setDisable(selectedSku == null || !detail.purchasable());
  }

  private void addToCart() {
    if (selectedSku == null) {
      return;
    }
    Sku sku = selectedSku;
    int delta = quantity;
    addToCartButton.setDisable(true);
    addToCartButton.setText("Adding…");
    hideFeedback();

    tasks.run(
        "Adding to cart…",
        () -> addSkuWithRevisionRetry(sku, delta),
        snapshot -> {
          state.applyCart(snapshot);
          addToCartButton.setText("Add to cart");
          updateSelectionUi();
          showFeedback("Added to your cart.", false, true);
        },
        exception -> {
          addToCartButton.setText("Add to cart");
          updateSelectionUi();
          showFeedback(tasks.describeError(exception), true, false);
        });
  }

  private CartSnapshot addSkuWithRevisionRetry(Sku sku, int delta)
      throws IOException, InterruptedException {
    CartSnapshot current = state.cartSnapshot();
    if (current == null || current.cart() == null) {
      current = commerceApi.getCart();
    }
    try {
      return putQuantity(current, sku, delta);
    } catch (ApiException conflict) {
      if ("CART_REVISION_MISMATCH".equals(conflict.code())) {
        CartSnapshot refreshed = commerceApi.getCart();
        return putQuantity(refreshed, sku, delta);
      }
      throw conflict;
    }
  }

  private CartSnapshot putQuantity(CartSnapshot current, Sku sku, int delta)
      throws IOException, InterruptedException {
    int existing = current.cart() == null ? 0 : current.cart().quantityForSku(sku.skuId());
    int maxAllowed = Math.min(99, sku.availableQuantity());
    if (existing >= maxAllowed) {
      throw new ApiException(
          409, "STOCK_LIMIT_REACHED", null, null, false);
    }
    int target = Math.min(maxAllowed, existing + delta);
    return commerceApi.setCartItemQuantity(
        sku.skuId(), target, current.ifMatchValue(), UUID.randomUUID().toString());
  }

  private void loadDiscoveryStrips() {
    tasks.runSilent(
        () -> catalogApi.getRelatedRecommendations(detail.articleId(), 4),
        this::showRelated,
        ignored -> {
        });
    tasks.runSilent(
        () -> catalogApi.listSimilarArticles(detail.articleId()),
        this::showSimilar,
        ignored -> {
        });
  }

  private void showRelated(Recommendations recommendations) {
    relatedGrid.getChildren().clear();
    List<RecommendationItem> items = recommendations == null || recommendations.items() == null
        ? List.of()
        : recommendations.items();
    String requestId = recommendations == null ? null : recommendations.requestId();
    List<String> articleIds = new ArrayList<>();
    items.stream()
        .filter(item -> item != null && item.article() != null)
        .forEach(
            item -> {
              articleIds.add(item.article().articleId());
              relatedGrid
                  .getChildren()
                  .add(
                      ProductCard.recommendationCard(
                          item.article(),
                          item.reasonCode(),
                          state,
                          a -> onOpenArticle.accept(a, requestId),
                          onToggleFavorite));
            });
    tracker.trackImpressions("rec:RELATED:" + detail.articleId(), articleIds, requestId);
    boolean visible = !relatedGrid.getChildren().isEmpty();
    relatedSection.setVisible(visible);
    relatedSection.setManaged(visible);
  }

  private void showSimilar(ArticlePage page) {
    similarGrid.getChildren().clear();
    List<ArticleSummary> items = page == null || page.items() == null ? List.of() : page.items();
    items.forEach(
        article -> similarGrid
            .getChildren()
            .add(
                ProductCard.recommendationCard(
                    article, null, state, a -> onOpenArticle.accept(a, null), onToggleFavorite)));
    tracker.trackImpressions(
        "similar:" + detail.articleId(),
        items.stream().map(ArticleSummary::articleId).toList(),
        null);
    boolean visible = !similarGrid.getChildren().isEmpty();
    similarSection.setVisible(visible);
    similarSection.setManaged(visible);
  }

  private void updateFavoriteButton() {
    boolean saved = state.isFavorite(detail.articleId());
    favoriteButton.setText(saved ? "♥ Saved in favorites" : "♡ Save to favorites");
  }

  private ArticleSummary asSummary() {
    return new ArticleSummary(
        detail.articleId(),
        detail.title(),
        detail.imageUrl(),
        detail.price(),
        null,
        detail.availability(),
        detail.purchasable());
  }

  private void showFeedback(String message, boolean error, boolean showCartLink) {
    String display = "STOCK_LIMIT_REACHED".equals(message) || message.contains("STOCK_LIMIT_REACHED")
        ? "You already have the maximum available stock for this variant in your cart."
        : message;
    actionFeedback.getStyleClass().removeAll("inline-error", "inline-success");
    actionFeedback.getStyleClass().add(error ? "inline-error" : "inline-success");
    actionFeedback.setText(display);
    actionFeedback.setVisible(true);
    actionFeedback.setManaged(true);
    viewCartButton.setVisible(showCartLink);
    viewCartButton.setManaged(showCartLink);
  }

  private void hideFeedback() {
    actionFeedback.setText("");
    actionFeedback.setVisible(false);
    actionFeedback.setManaged(false);
    viewCartButton.setVisible(false);
    viewCartButton.setManaged(false);
  }
}

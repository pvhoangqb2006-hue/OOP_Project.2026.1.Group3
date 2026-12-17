package group3.frontend.ui.storefront;

import group3.frontend.api.ApiException;
import group3.frontend.api.CatalogApi;
import group3.frontend.api.CommerceApi;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.api.dto.CatalogDtos.Sku;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import group3.frontend.domain.catalog.CatalogTaxonomyRegistry;
import group3.frontend.domain.catalog.StoreDepartment;
import group3.frontend.domain.recommendation.RecommendationRailResult;
import group3.frontend.domain.recommendation.RecommendationStrategy;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.tracking.EventTracker;
import group3.frontend.ui.BasePageView;
import group3.frontend.ui.components.ProductCard;
import group3.frontend.ui.components.UiHelpers;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.collections.SetChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public final class ProductDetailView extends BasePageView {
  private static final int RAIL_LIMIT = 6;

  private record RailSlot(
      RecommendationStrategy strategy,
      VBox section,
      Label titleLabel,
      Label subtitleLabel,
      FlowPane grid) {}

  private final CatalogTaxonomyRegistry taxonomyRegistry;
  private final List<RecommendationStrategy> strategies;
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
  private final Consumer<StoreDepartment> onSelectDepartment;
  private final Consumer<Category> onSelectCategory;

  private final ArticleDetail detail;
  private final long openedAtMs = System.currentTimeMillis();
  private final AtomicBoolean viewEventFlushed = new AtomicBoolean(false);
  private final StackPane mainImageHolder = new StackPane();
  private final Label priceLabel = new Label();
  private final Label stockLabel = new Label();
  private final Label quantityLabel = new Label("1");
  private final Button minusButton = new Button("−");
  private final Button plusButton = new Button("+");
  private final Button addToCartButton = new Button("Add to bag");
  private final Button viewCartButton = new Button("View bag");
  private final Label actionFeedback = new Label();
  private final Button favoriteButton = new Button();

  private final Map<String, RailSlot> railSlots = new LinkedHashMap<>();
  private final Label emptyRecommendationsNote = new Label(
      "More recommendations will appear here as more items are added to the catalog.");

  private final List<Button> skuButtons = new ArrayList<>();
  private Sku selectedSku;
  private int quantity = 1;
  private int pendingRails = 0;

  public ProductDetailView(
      ArticleDetail detail,
      String sourceRecommendationRequestId,
      CatalogTaxonomyRegistry taxonomyRegistry,
      List<RecommendationStrategy> strategies,
      CatalogApi catalogApi,
      CommerceApi commerceApi,
      AppState state,
      ApiTaskRunner tasks,
      EventTracker tracker,
      Runnable onBack,
      Runnable onOpenCart,
      BiConsumer<ArticleSummary, String> onOpenArticle,
      Consumer<ArticleSummary> onToggleFavorite,
      Consumer<StoreDepartment> onSelectDepartment,
      Consumer<Category> onSelectCategory) {
    this.detail = Objects.requireNonNull(detail, "detail");
    this.sourceRecommendationRequestId = sourceRecommendationRequestId;
    this.taxonomyRegistry = Objects.requireNonNull(taxonomyRegistry, "taxonomyRegistry");
    this.strategies = Objects.requireNonNull(strategies, "strategies");
    this.catalogApi = Objects.requireNonNull(catalogApi, "catalogApi");
    this.commerceApi = Objects.requireNonNull(commerceApi, "commerceApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.tracker = Objects.requireNonNull(tracker, "tracker");
    this.onBack = Objects.requireNonNull(onBack, "onBack");
    this.onOpenCart = Objects.requireNonNull(onOpenCart, "onOpenCart");
    this.onOpenArticle = Objects.requireNonNull(onOpenArticle, "onOpenArticle");
    this.onToggleFavorite = Objects.requireNonNull(onToggleFavorite, "onToggleFavorite");
    this.onSelectDepartment = Objects.requireNonNull(onSelectDepartment, "onSelectDepartment");
    this.onSelectCategory = Objects.requireNonNull(onSelectCategory, "onSelectCategory");

    HBox breadcrumbBar = buildBreadcrumbBar();

    VBox galleryColumn = buildGallery();
    VBox infoColumn = buildInfoColumn();
    HBox.setHgrow(infoColumn, Priority.ALWAYS);
    HBox heroRow = new HBox(36, galleryColumn, infoColumn);
    heroRow.setAlignment(Pos.TOP_LEFT);

    VBox railsContainer = new VBox(24);
    for (RecommendationStrategy strategy : strategies) {
      Label railTitle = new Label(strategy.title(detail, selectedSku));
      railTitle.getStyleClass().add("section-title");
      Label railSubtitle = new Label(strategy.subtitle(detail, selectedSku));
      railSubtitle.getStyleClass().add("rail-subtitle");
      FlowPane railGrid = new FlowPane(14, 14);
      VBox section = new VBox(10, new VBox(2, railTitle, railSubtitle), railGrid);
      section.setVisible(false);
      section.setManaged(false);
      RailSlot slot = new RailSlot(strategy, section, railTitle, railSubtitle, railGrid);
      railSlots.put(strategy.railId(), slot);
      railsContainer.getChildren().add(section);
    }

    emptyRecommendationsNote.getStyleClass().add("muted");
    emptyRecommendationsNote.setVisible(false);
    emptyRecommendationsNote.setManaged(false);

    VBox content = new VBox(
        26,
        breadcrumbBar,
        heroRow,
        new Separator(),
        railsContainer,
        emptyRecommendationsNote);
    content.setPadding(new Insets(22, 38, 56, 38));

    setContent(content);
    loadDiscoveryStrips();
  }

  @Override
  protected void onViewportWidthChanged(double wrapWidth) {
    for (RailSlot slot : railSlots.values()) {
      slot.grid().setPrefWrapLength(wrapWidth);
    }
  }

  public void flushViewEvent() {
    if (viewEventFlushed.compareAndSet(false, true)) {
      long dwellMs = Math.max(0L, System.currentTimeMillis() - openedAtMs);
      tracker.trackView(detail.articleId(), sourceRecommendationRequestId, dwellMs);
    }
  }

  private HBox buildBreadcrumbBar() {
    Button homeBtn = new Button("Home");
    homeBtn.getStyleClass().add("breadcrumb-link");
    homeBtn.setOnAction(event -> onBack.run());

    HBox bar = new HBox(6, homeBtn);
    bar.setAlignment(Pos.CENTER_LEFT);
    bar.getStyleClass().add("breadcrumb-bar");

    Optional<StoreDepartment> inferredDept =
        taxonomyRegistry.resolveDepartmentForCategory(detail.category());
    if (inferredDept.isPresent()) {
      StoreDepartment dept = inferredDept.get();
      Label sepDept = new Label("/");
      sepDept.getStyleClass().add("breadcrumb-sep");
      Button deptBtn = new Button(dept.displayName());
      deptBtn.getStyleClass().add("breadcrumb-link");
      deptBtn.setOnAction(event -> onSelectDepartment.accept(dept));
      bar.getChildren().addAll(sepDept, deptBtn);
    }

    if (detail.category() != null && detail.category().name() != null) {
      Label sepCat = new Label("/");
      sepCat.getStyleClass().add("breadcrumb-sep");
      Button catBtn = new Button(detail.category().name());
      catBtn.getStyleClass().add("breadcrumb-link");
      catBtn.setOnAction(event -> onSelectCategory.accept(detail.category()));
      bar.getChildren().addAll(sepCat, catBtn);
    }

    Label sepTitle = new Label("/");
    sepTitle.getStyleClass().add("breadcrumb-sep");
    Label currentTitle = new Label(detail.title());
    currentTitle.getStyleClass().add("muted");
    bar.getChildren().addAll(sepTitle, currentTitle);
    return bar;
  }

  private VBox buildGallery() {
    List<String> urls = collectImages();
    String initialUrl = urls.isEmpty() ? null : urls.getFirst();
    setMainImage(initialUrl);

    VBox gallery = new VBox(12, mainImageHolder);
    if (urls.size() > 1) {
      FlowPane thumbs = new FlowPane(8, 8);
      thumbs.setPrefWrapLength(420);
      for (String url : urls) {
        StackPane thumb = UiHelpers.productImageFrame(url, 72, 84);
        thumb.getStyleClass().add("gallery-thumb");
        thumb.setOnMouseClicked(event -> setMainImage(url));
        thumbs.getChildren().add(thumb);
      }
      gallery.getChildren().add(thumbs);
    }
    return gallery;
  }

  private void setMainImage(String url) {
    mainImageHolder.getChildren().setAll(UiHelpers.productImageFrame(url, 420, 500));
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

    Label category = new Label(
        detail.category() == null ? "" : "Category · " + detail.category().name());
    category.getStyleClass().add("muted");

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
    addToCartButton.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(addToCartButton, Priority.ALWAYS);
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

    Label descriptionHeading = new Label("Description & fit");
    descriptionHeading.getStyleClass().add("section-subtitle");
    Label description = new Label(
        UiHelpers.nonBlank(detail.description(), "No product description available."));
    description.setWrapText(true);

    Label deliveryLine1 = new Label("• Complimentary standard delivery for orders from 500,000 ₫");
    deliveryLine1.getStyleClass().add("muted");
    Label deliveryLine2 = new Label("• Easy return & refund requests directly from Orders");
    deliveryLine2.getStyleClass().add("muted");
    VBox deliveryBox = new VBox(
        6, descriptionHeading, description, new Separator(), deliveryLine1, deliveryLine2);
    deliveryBox.getStyleClass().add("delivery-box");

    updateSelectionUi();

    VBox info = new VBox(
        14,
        brand,
        title,
        priceLabel,
        category,
        stockLabel,
        skuSection,
        qtyBox,
        primaryActions,
        feedbackRow,
        deliveryBox);
    info.setPrefWidth(460);
    info.setMaxWidth(560);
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

    Label heading = new Label("Select color & size");
    heading.getStyleClass().add("section-subtitle");

    FlowPane chips = new FlowPane(8, 8);
    chips.setPrefWrapLength(460);
    for (Sku sku : skus) {
      String text = UiHelpers.nonBlank(sku.color(), "Standard")
          + " · "
          + UiHelpers.nonBlank(sku.size(), "One size");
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
    String previousColor = selectedSku == null ? null : selectedSku.color();
    selectedSku = sku;
    quantity = 1;
    for (Button chip : skuButtons) {
      chip.getStyleClass().remove("sku-chip-selected");
    }
    clickedChip.getStyleClass().add("sku-chip-selected");
    hideFeedback();
    updateSelectionUi();

    String nextColor = sku.color();
    if (nextColor != null && !nextColor.isBlank() && !nextColor.equalsIgnoreCase(previousColor)) {
      for (RailSlot slot : railSlots.values()) {
        if (slot.strategy().respondsToColorChange()) {
          runStrategy(slot);
        }
      }
    }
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
        "Adding to bag…",
        () -> addSkuWithRevisionRetry(sku, delta),
        snapshot -> {
          state.applyCart(snapshot);
          addToCartButton.setText("Add to bag");
          updateSelectionUi();
          showFeedback("Added to your bag.", false, true);
        },
        exception -> {
          addToCartButton.setText("Add to bag");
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
      throw new ApiException(409, "STOCK_LIMIT_REACHED", null, null, false);
    }
    int target = Math.min(maxAllowed, existing + delta);
    return commerceApi.setCartItemQuantity(
        sku.skuId(), target, current.ifMatchValue(), UUID.randomUUID().toString());
  }

  private void loadDiscoveryStrips() {
    pendingRails = railSlots.size();
    for (RailSlot slot : railSlots.values()) {
      runStrategy(slot);
    }
  }

  private void runStrategy(RailSlot slot) {
    Sku currentSku = selectedSku;
    slot.titleLabel().setText(slot.strategy().title(detail, currentSku));
    slot.subtitleLabel().setText(slot.strategy().subtitle(detail, currentSku));

    tasks.runSilent(
        () -> slot.strategy().fetch(detail, currentSku, catalogApi, RAIL_LIMIT),
        result -> {
          renderRailResult(slot, result);
          onRailSettled();
        },
        ignored -> onRailSettled());
  }

  private void renderRailResult(RailSlot slot, RecommendationRailResult result) {
    slot.grid().getChildren().clear();
    List<ArticleSummary> items = result == null || result.items() == null ? List.of() : result.items();
    String requestId = result == null ? null : result.requestId();
    Map<String, String> reasons = result == null ? Map.of() : result.reasonByArticleId();

    List<String> articleIds = new ArrayList<>();
    for (ArticleSummary article : items) {
      articleIds.add(article.articleId());
      slot.grid()
          .getChildren()
          .add(
              ProductCard.recommendationCard(
                  article,
                  reasons.get(article.articleId()),
                  state,
                  a -> onOpenArticle.accept(a, requestId),
                  onToggleFavorite));
    }
    tracker.trackImpressions(
        slot.strategy().railId() + ":" + detail.articleId(), articleIds, requestId);

    boolean visible = !slot.grid().getChildren().isEmpty();
    slot.section().setVisible(visible);
    slot.section().setManaged(visible);
  }

  private void onRailSettled() {
    pendingRails = Math.max(0, pendingRails - 1);
    if (pendingRails == 0) {
      boolean anyVisible = railSlots.values().stream().anyMatch(slot -> slot.section().isVisible());
      emptyRecommendationsNote.setVisible(!anyVisible);
      emptyRecommendationsNote.setManaged(!anyVisible);
    }
  }

  private void updateFavoriteButton() {
    boolean saved = state.isFavorite(detail.articleId());
    favoriteButton.setText(saved ? "♥ Saved" : "♡ Save");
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
        ? "You already have the maximum available stock for this variant in your bag."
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

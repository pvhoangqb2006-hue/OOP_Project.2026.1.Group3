package group3.frontend.ui.storefront;

import group3.frontend.api.ApiException;
import group3.frontend.api.CatalogApi;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.CatalogPage;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.api.dto.CatalogDtos.RecommendationItem;
import group3.frontend.api.dto.CatalogDtos.Recommendations;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.tracking.EventTracker;
import group3.frontend.ui.components.ProductCard;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public final class StorefrontView extends ScrollPane {
  private static final int PAGE_SIZE = 12;
  private static final Category ALL_CATEGORIES = new Category(null, "All categories");

  private record SortOption(String code, String label) {
    @Override
    public String toString() {
      return label;
    }
  }

  private static final List<SortOption> SORT_OPTIONS = List.of(
      new SortOption(null, "Default order"),
      new SortOption("NEWEST", "Newest"),
      new SortOption("BEST_SELLING", "Best selling"),
      new SortOption("PRICE_ASC", "Price: low to high"),
      new SortOption("PRICE_DESC", "Price: high to low"),
      new SortOption("NAME", "Name: A–Z"));

  private final CatalogApi catalogApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final EventTracker tracker;
  private final BiConsumer<ArticleSummary, String> onOpenArticle;
  private final Consumer<ArticleSummary> onToggleFavorite;

  private final List<ArticleSummary> displayedArticles = new ArrayList<>();
  private final FlowPane homeRecommendationGrid = new FlowPane(14, 14);
  private final FlowPane personalizedGrid = new FlowPane(14, 14);
  private final FlowPane productGrid = new FlowPane(18, 18);

  private final Label homeRecommendationStatus = new Label();
  private final Label personalizedStatus = new Label();
  private final VBox personalizedSection = new VBox(10);

  private final ComboBox<Category> categoryBox = new ComboBox<>();
  private final ComboBox<SortOption> sortBox = new ComboBox<>();
  private final TextField brandField = new TextField();
  private final TextField sizeField = new TextField();
  private final TextField colorField = new TextField();
  private final TextField minPriceField = new TextField();
  private final TextField maxPriceField = new TextField();
  private final Label filterErrorLabel = new Label();

  private final Label emptyCatalogLabel = new Label("No products found.");
  private final Button loadMoreButton = new Button("Load more");

  private String activeQuery = "";
  private CatalogFilter activeFilter = CatalogFilter.empty();
  private String nextCursor;

  public StorefrontView(
      CatalogApi catalogApi,
      AppState state,
      ApiTaskRunner tasks,
      EventTracker tracker,
      BiConsumer<ArticleSummary, String> onOpenArticle,
      Consumer<ArticleSummary> onToggleFavorite) {
    this.catalogApi = Objects.requireNonNull(catalogApi, "catalogApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.tracker = Objects.requireNonNull(tracker, "tracker");
    this.onOpenArticle = Objects.requireNonNull(onOpenArticle, "onOpenArticle");
    this.onToggleFavorite = Objects.requireNonNull(onToggleFavorite, "onToggleFavorite");

    Label heroEyebrow = new Label("THE NEW SEASON");
    heroEyebrow.getStyleClass().add("eyebrow");
    Label heroTitle = new Label("Pieces to make your own.");
    heroTitle.getStyleClass().add("hero-title");
    Label heroText = new Label("Explore the collection, save favorites, and build your wardrobe.");
    heroText.getStyleClass().add("muted");
    VBox hero = new VBox(8, heroEyebrow, heroTitle, heroText);
    hero.getStyleClass().add("hero");

    Label homeRecTitle = new Label("Picked for you");
    homeRecTitle.getStyleClass().add("section-title");
    homeRecommendationStatus.getStyleClass().add("muted");
    VBox homeRecommendations = new VBox(10, homeRecTitle, homeRecommendationStatus, homeRecommendationGrid);

    Label personalizedTitle = new Label("Inspired by your activity");
    personalizedTitle.getStyleClass().add("section-title");
    personalizedStatus.getStyleClass().add("muted");
    personalizedSection
        .getChildren()
        .addAll(personalizedTitle, personalizedStatus, personalizedGrid);
    personalizedSection.setVisible(false);
    personalizedSection.setManaged(false);

    Label productsTitle = new Label("Shop the collection");
    productsTitle.getStyleClass().add("section-title");
    VBox filterBar = buildFilterBar();

    productGrid.setAlignment(Pos.TOP_LEFT);
    emptyCatalogLabel.getStyleClass().add("muted");
    emptyCatalogLabel.setVisible(false);
    emptyCatalogLabel.setManaged(false);

    loadMoreButton.getStyleClass().add("quiet-button");
    loadMoreButton.setVisible(false);
    loadMoreButton.setManaged(false);
    loadMoreButton.disableProperty().bind(state.busyProperty());
    loadMoreButton.setOnAction(event -> loadNextPage());

    VBox products = new VBox(16, productsTitle, filterBar, emptyCatalogLabel, productGrid, loadMoreButton);

    VBox content = new VBox(28, hero, homeRecommendations, personalizedSection, products);
    content.setPadding(new Insets(28, 38, 50, 38));

    setContent(content);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");

    viewportBoundsProperty()
        .addListener(
            (obs, oldBounds, bounds) -> {
              if (bounds != null && bounds.getWidth() > 120) {
                double wrapWidth = Math.max(400, bounds.getWidth() - 80);
                productGrid.setPrefWrapLength(wrapWidth);
                homeRecommendationGrid.setPrefWrapLength(wrapWidth);
                personalizedGrid.setPrefWrapLength(wrapWidth);
              }
            });
  }

  public void displayInitialData(CatalogPage page, List<Category> categories) {
    activeQuery = "";
    populateCategories(categories);
    resetFilterControls();
    activeFilter = CatalogFilter.empty();
    showCatalog(page, false);
    loadRecommendations();
  }

  public void search(String query) {
    activeQuery = query == null ? "" : query.strip();
    applyFilters();
  }

  public void loadRecommendations() {
    homeRecommendationStatus.setText("Loading recommendations…");
    tasks.runSilent(
        () -> catalogApi.getHomeRecommendations(4),
        this::showHomeRecommendations,
        exception -> homeRecommendationStatus.setText("Recommendations are temporarily unavailable."));

    tasks.runSilent(
        () -> catalogApi.getPersonalizedRecommendations(4),
        this::showPersonalizedRecommendations,
        exception -> {
          personalizedSection.setVisible(false);
          personalizedSection.setManaged(false);
        });
  }

  private VBox buildFilterBar() {
    categoryBox.getItems().setAll(ALL_CATEGORIES);
    categoryBox.setValue(ALL_CATEGORIES);
    categoryBox.setPrefWidth(170);

    sortBox.getItems().setAll(SORT_OPTIONS);
    sortBox.setValue(SORT_OPTIONS.getFirst());
    sortBox.setPrefWidth(175);

    brandField.setPromptText("Brand");
    brandField.setPrefWidth(120);
    sizeField.setPromptText("Size (M, L…)");
    sizeField.setPrefWidth(95);
    colorField.setPromptText("Color");
    colorField.setPrefWidth(105);
    minPriceField.setPromptText("Min ₫");
    minPriceField.setPrefWidth(95);
    maxPriceField.setPromptText("Max ₫");
    maxPriceField.setPrefWidth(95);

    Button applyButton = new Button("Apply");
    applyButton.getStyleClass().add("primary-button");
    applyButton.disableProperty().bind(state.busyProperty());
    applyButton.setOnAction(event -> applyFilters());

    Button clearButton = new Button("Clear");
    clearButton.getStyleClass().add("quiet-button");
    clearButton.disableProperty().bind(state.busyProperty());
    clearButton.setOnAction(
        event -> {
          resetFilterControls();
          applyFilters();
        });

    brandField.setOnAction(event -> applyFilters());
    sizeField.setOnAction(event -> applyFilters());
    colorField.setOnAction(event -> applyFilters());
    minPriceField.setOnAction(event -> applyFilters());
    maxPriceField.setOnAction(event -> applyFilters());
    categoryBox.setOnAction(event -> applyFilters());
    sortBox.setOnAction(event -> applyFilters());

    FlowPane controls = new FlowPane(
        10,
        10,
        categoryBox,
        sortBox,
        brandField,
        sizeField,
        colorField,
        minPriceField,
        maxPriceField,
        new HBox(8, applyButton, clearButton));
    controls.setAlignment(Pos.CENTER_LEFT);

    filterErrorLabel.getStyleClass().add("inline-error");
    filterErrorLabel.setVisible(false);
    filterErrorLabel.setManaged(false);

    VBox bar = new VBox(8, controls, filterErrorLabel);
    bar.getStyleClass().add("filter-bar");
    return bar;
  }

  private void populateCategories(List<Category> categories) {
    Category previous = categoryBox.getValue();
    categoryBox.setOnAction(null);
    categoryBox.getItems().clear();
    categoryBox.getItems().add(ALL_CATEGORIES);
    if (categories != null) {
      categoryBox.getItems().addAll(categories);
    }
    if (previous != null && categoryBox.getItems().contains(previous)) {
      categoryBox.setValue(previous);
    } else {
      categoryBox.setValue(ALL_CATEGORIES);
    }
    categoryBox.setOnAction(event -> applyFilters());
  }

  private void resetFilterControls() {
    categoryBox.setOnAction(null);
    sortBox.setOnAction(null);
    categoryBox.setValue(ALL_CATEGORIES);
    sortBox.setValue(SORT_OPTIONS.getFirst());
    brandField.clear();
    sizeField.clear();
    colorField.clear();
    minPriceField.clear();
    maxPriceField.clear();
    hideFilterError();
    categoryBox.setOnAction(event -> applyFilters());
    sortBox.setOnAction(event -> applyFilters());
  }

  private void applyFilters() {
    BigDecimal minPrice;
    BigDecimal maxPrice;
    try {
      minPrice = parsePrice(minPriceField.getText());
      maxPrice = parsePrice(maxPriceField.getText());
    } catch (NumberFormatException exception) {
      showFilterError("Price filters must be non-negative numbers.");
      return;
    }
    if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
      showFilterError("Minimum price cannot be greater than maximum price.");
      return;
    }
    hideFilterError();

    Category selectedCategory = categoryBox.getValue();
    SortOption selectedSort = sortBox.getValue();
    activeFilter = new CatalogFilter(
        activeQuery,
        selectedCategory == null ? null : selectedCategory.categoryId(),
        blankToNull(brandField.getText()),
        minPrice,
        maxPrice,
        blankToNull(sizeField.getText()),
        blankToNull(colorField.getText()),
        selectedSort == null ? null : selectedSort.code());

    tasks.run(
        "Loading products…",
        () -> catalogApi.listArticles(activeFilter, null, PAGE_SIZE),
        page -> showCatalog(page, false),
        exception -> {
          if (exception instanceof ApiException apiEx
              && "INVALID_PRICE_RANGE".equals(apiEx.code())) {
            showFilterError(apiEx.friendlyMessage());
          } else {
            state.setError(tasks.describeError(exception));
          }
        });
  }

  private void loadNextPage() {
    if (nextCursor == null) {
      return;
    }
    tasks.run(
        "Loading more products…",
        () -> catalogApi.listArticles(activeFilter, nextCursor, PAGE_SIZE),
        page -> showCatalog(page, true),
        exception -> {
          if (exception instanceof ApiException apiEx && "CURSOR_EXPIRED".equals(apiEx.code())) {
            applyFilters();
          } else {
            state.setError(tasks.describeError(exception));
          }
        });
  }

  private void showCatalog(CatalogPage page, boolean append) {
    if (!append) {
      displayedArticles.clear();
      productGrid.getChildren().clear();
    }
    List<ArticleSummary> items = page.items() == null ? List.of() : page.items();
    displayedArticles.addAll(items);
    items.forEach(
        article -> productGrid
            .getChildren()
            .add(
                ProductCard.catalogCard(
                    article, state, a -> onOpenArticle.accept(a, null), onToggleFavorite)));
    tracker.trackImpressions(
        "catalog", items.stream().map(ArticleSummary::articleId).toList(), null);
    nextCursor = page.nextCursor();
    boolean hasMore = nextCursor != null && !nextCursor.isBlank();
    loadMoreButton.setVisible(hasMore);
    loadMoreButton.setManaged(hasMore);

    boolean isEmpty = displayedArticles.isEmpty();
    if (isEmpty) {
      emptyCatalogLabel.setText(
          activeQuery.isEmpty() && !activeFilter.hasActiveFilters()
              ? "No products available yet."
              : "No products match your search or filters.");
    }
    emptyCatalogLabel.setVisible(isEmpty);
    emptyCatalogLabel.setManaged(isEmpty);
  }

  private void showHomeRecommendations(Recommendations recommendations) {
    homeRecommendationGrid.getChildren().clear();
    List<RecommendationItem> items = recommendations.items();
    if (items == null || items.isEmpty()) {
      homeRecommendationStatus.setText("Browse the collection to discover more.");
      return;
    }
    homeRecommendationStatus.setText(
        recommendations.fallback()
            ? "Popular pieces for this visit"
            : "Picked based on this visit");
    String requestId = recommendations.requestId();
    List<String> articleIds = new ArrayList<>();
    items.stream()
        .filter(item -> item != null && item.article() != null)
        .forEach(
            item -> {
              articleIds.add(item.article().articleId());
              homeRecommendationGrid
                  .getChildren()
                  .add(
                      ProductCard.recommendationCard(
                          item.article(),
                          item.reasonCode(),
                          state,
                          a -> onOpenArticle.accept(a, requestId),
                          onToggleFavorite));
            });
    tracker.trackImpressions("rec:HOME", articleIds, requestId);
  }

  private void showPersonalizedRecommendations(Recommendations recommendations) {
    personalizedGrid.getChildren().clear();
    List<RecommendationItem> items = recommendations.items();
    if (items == null || items.isEmpty()) {
      personalizedSection.setVisible(false);
      personalizedSection.setManaged(false);
      return;
    }
    personalizedStatus.setText(
        recommendations.fallback()
            ? "Trending favorites across the store"
            : "Tailored to what you browse and save");
    String requestId = recommendations.requestId();
    List<String> articleIds = new ArrayList<>();
    items.stream()
        .filter(item -> item != null && item.article() != null)
        .forEach(
            item -> {
              articleIds.add(item.article().articleId());
              personalizedGrid
                  .getChildren()
                  .add(
                      ProductCard.recommendationCard(
                          item.article(),
                          item.reasonCode(),
                          state,
                          a -> onOpenArticle.accept(a, requestId),
                          onToggleFavorite));
            });
    tracker.trackImpressions("rec:PERSONALIZED", articleIds, requestId);
    personalizedSection.setVisible(true);
    personalizedSection.setManaged(true);
  }

  private void showFilterError(String message) {
    filterErrorLabel.setText(message);
    filterErrorLabel.setVisible(true);
    filterErrorLabel.setManaged(true);
  }

  private void hideFilterError() {
    filterErrorLabel.setText("");
    filterErrorLabel.setVisible(false);
    filterErrorLabel.setManaged(false);
  }

  private static BigDecimal parsePrice(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    BigDecimal value = new BigDecimal(raw.trim().replace(",", ""));
    if (value.compareTo(BigDecimal.ZERO) < 0) {
      throw new NumberFormatException("negative");
    }
    return value;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}

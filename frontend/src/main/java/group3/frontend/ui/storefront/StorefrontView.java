package group3.frontend.ui.storefront;

import group3.frontend.api.ApiException;
import group3.frontend.api.CatalogApi;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.CatalogPage;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.api.dto.CatalogDtos.RecommendationItem;
import group3.frontend.api.dto.CatalogDtos.Recommendations;
import group3.frontend.domain.catalog.CatalogTaxonomyRegistry;
import group3.frontend.domain.catalog.StoreDepartment;
import group3.frontend.domain.catalog.TaxonomyModels.EditorialCampaign;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.tracking.EventTracker;
import group3.frontend.ui.BasePageView;
import group3.frontend.ui.components.ProductCard;
import group3.frontend.ui.components.UiHelpers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

public final class StorefrontView extends BasePageView {
  private static final int PAGE_SIZE = 12;
  private static final int RAIL_LIMIT = 6;
  private static final Category ALL_CATEGORIES = new Category(null, "All categories");
  private static final String ALL_COLORS = "All colors";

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

  private final CatalogTaxonomyRegistry registry;
  private final CatalogApi catalogApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final EventTracker tracker;
  private final BiConsumer<ArticleSummary, String> onOpenArticle;
  private final Consumer<ArticleSummary> onToggleFavorite;

  private final List<Category> liveCategories = new ArrayList<>();
  private final List<ArticleSummary> displayedArticles = new ArrayList<>();
  private final FlowPane departmentGrid = new FlowPane(14, 14);
  private final VBox hotHitsSection = new VBox(10);
  private final FlowPane hotHitsGrid = new FlowPane(14, 14);
  private final VBox newCollectionsSection = new VBox(10);
  private final FlowPane newCollectionsGrid = new FlowPane(14, 14);
  private final VBox categoriesSection = new VBox(10);
  private final FlowPane categoriesStrip = new FlowPane(12, 12);

  private final FlowPane homeRecommendationGrid = new FlowPane(14, 14);
  private final FlowPane personalizedGrid = new FlowPane(14, 14);
  private final FlowPane productGrid = new FlowPane(18, 18);

  private final Label homeRecommendationStatus = new Label();
  private final Label personalizedStatus = new Label();
  private final VBox personalizedSection = new VBox(10);

  private final Label collectionTitle = new Label("Shop the collection");
  private final FlowPane activeChipsBar = new FlowPane(8, 8);
  private final VBox collectionSection = new VBox(14);

  private final ComboBox<Category> categoryBox = new ComboBox<>();
  private final ComboBox<SortOption> sortBox = new ComboBox<>();
  private final ComboBox<String> colorBox = new ComboBox<>();
  private final TextField brandField = new TextField();
  private final TextField sizeField = new TextField();
  private final TextField minPriceField = new TextField();
  private final TextField maxPriceField = new TextField();
  private final Label filterErrorLabel = new Label();

  private final Label emptyCatalogLabel = new Label("No products found.");
  private final Button loadMoreButton = new Button("Load more");

  private String activeQuery = "";
  private CatalogFilter activeFilter = CatalogFilter.empty();
  private String nextCursor;
  private String customCollectionHeading;

  public StorefrontView(
      CatalogTaxonomyRegistry registry,
      CatalogApi catalogApi,
      AppState state,
      ApiTaskRunner tasks,
      EventTracker tracker,
      BiConsumer<ArticleSummary, String> onOpenArticle,
      Consumer<ArticleSummary> onToggleFavorite) {
    this.registry = Objects.requireNonNull(registry, "registry");
    this.catalogApi = Objects.requireNonNull(catalogApi, "catalogApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.tracker = Objects.requireNonNull(tracker, "tracker");
    this.onOpenArticle = Objects.requireNonNull(onOpenArticle, "onOpenArticle");
    this.onToggleFavorite = Objects.requireNonNull(onToggleFavorite, "onToggleFavorite");

    VBox heroBanner = buildEditorialHero();
    VBox departmentShowcase = buildDepartmentShowcase();
    HBox spotlightRow = buildSpotlightRow();

    buildRailHeader(
        hotHitsSection,
        "Hot Hits",
        "Most loved and top-selling pieces right now",
        () -> applyExternalFilter(
            "Hot Hits — Best Sellers",
            new CatalogFilter("", null, null, null, null, null, null, "BEST_SELLING")),
        hotHitsGrid);

    buildRailHeader(
        newCollectionsSection,
        "New Collections",
        "Latest seasonal arrivals across all departments",
        () -> applyExternalFilter(
            "New Collections",
            new CatalogFilter("", null, null, null, null, null, null, "NEWEST")),
        newCollectionsGrid);

    Label catHeading = new Label("Shop by category");
    catHeading.getStyleClass().add("section-title");
    categoriesSection.getChildren().addAll(catHeading, categoriesStrip);
    categoriesSection.setVisible(false);
    categoriesSection.setManaged(false);

    Label homeRecTitle = new Label("Picked for you");
    homeRecTitle.getStyleClass().add("section-title");
    homeRecommendationStatus.getStyleClass().add("muted");
    VBox homeRecommendations = new VBox(8, homeRecTitle, homeRecommendationStatus, homeRecommendationGrid);

    Label personalizedTitle = new Label("Inspired by your activity");
    personalizedTitle.getStyleClass().add("section-title");
    personalizedStatus.getStyleClass().add("muted");
    personalizedSection
        .getChildren()
        .addAll(personalizedTitle, personalizedStatus, personalizedGrid);
    personalizedSection.setVisible(false);
    personalizedSection.setManaged(false);

    collectionTitle.getStyleClass().add("section-title");
    activeChipsBar.setVisible(false);
    activeChipsBar.setManaged(false);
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

    collectionSection
        .getChildren()
        .addAll(
            collectionTitle,
            activeChipsBar,
            filterBar,
            emptyCatalogLabel,
            productGrid,
            loadMoreButton);

    VBox content = new VBox(
        30,
        heroBanner,
        departmentShowcase,
        spotlightRow,
        hotHitsSection,
        newCollectionsSection,
        categoriesSection,
        homeRecommendations,
        personalizedSection,
        collectionSection);
    content.setPadding(new Insets(24, 38, 56, 38));

    setContent(content);
  }

  @Override
  protected void onViewportWidthChanged(double wrapWidth) {
    departmentGrid.setPrefWrapLength(wrapWidth);
    productGrid.setPrefWrapLength(wrapWidth);
    hotHitsGrid.setPrefWrapLength(wrapWidth);
    newCollectionsGrid.setPrefWrapLength(wrapWidth);
    homeRecommendationGrid.setPrefWrapLength(wrapWidth);
    personalizedGrid.setPrefWrapLength(wrapWidth);
    categoriesStrip.setPrefWrapLength(wrapWidth);
  }

  public List<Category> currentCategories() {
    return List.copyOf(liveCategories);
  }

  public void displayInitialData(CatalogPage page, List<Category> categories) {
    activeQuery = "";
    customCollectionHeading = null;
    liveCategories.clear();
    if (categories != null) {
      liveCategories.addAll(categories);
    }
    populateCategories(liveCategories);
    renderCategoryTiles(liveCategories);
    resetFilterControls();
    activeFilter = CatalogFilter.empty();
    updateCollectionHeader();
    showCatalog(page, false);
    loadEditorialRails();
    loadRecommendations();
  }

  public void resetToHomepage() {
    activeQuery = "";
    customCollectionHeading = null;
    resetFilterControls();
    applyFilters(false);
    scrollToTop();
  }

  public void search(String query) {
    activeQuery = query == null ? "" : query.strip();
    customCollectionHeading = activeQuery.isEmpty() ? null : "Results for \"" + activeQuery + "\"";
    applyFilters(true);
  }

  public void applyExternalFilter(String heading, CatalogFilter filter) {
    CatalogFilter target = filter == null ? CatalogFilter.empty() : filter;
    activeQuery = target.query() == null ? "" : target.query().strip();
    customCollectionHeading = heading;
    syncFilterControls(target);
    applyFilters(true);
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

  private void loadEditorialRails() {
    tasks.runSilent(
        () -> catalogApi.listArticles(
            new CatalogFilter("", null, null, null, null, null, null, "BEST_SELLING"),
            null,
            RAIL_LIMIT),
        page -> renderEditorialRail(
            hotHitsSection,
            hotHitsGrid,
            page,
            "rail:HOT_HITS",
            "POPULAR"),
        ignored -> hideSection(hotHitsSection));

    tasks.runSilent(
        () -> catalogApi.listArticles(
            new CatalogFilter("", null, null, null, null, null, null, "NEWEST"),
            null,
            RAIL_LIMIT),
        page -> renderEditorialRail(
            newCollectionsSection,
            newCollectionsGrid,
            page,
            "rail:NEW_COLLECTIONS",
            null),
        ignored -> hideSection(newCollectionsSection));
  }

  private VBox buildEditorialHero() {
    Label eyebrow = new Label("THE SEASONAL EDIT");
    eyebrow.getStyleClass().add("hm-hero-eyebrow");

    Label title = new Label("Modern Essentials, Refined.");
    title.getStyleClass().add("hm-hero-title");
    title.setWrapText(true);

    Label subtitle = new Label(
        "New collections, everyday staples, and seasonal sale picks across every department.");
    subtitle.getStyleClass().add("hm-hero-subtitle");
    subtitle.setWrapText(true);

    Button ladiesBtn = new Button("Shop Ladies");
    ladiesBtn.getStyleClass().add("hero-cta-light");
    ladiesBtn.setOnAction(event -> openDepartment("LADIES"));

    Button menBtn = new Button("Shop Men");
    menBtn.getStyleClass().add("hero-cta-light");
    menBtn.setOnAction(event -> openDepartment("MEN"));

    Button saleBtn = new Button("Explore Sale");
    saleBtn.getStyleClass().add("hero-cta-outline");
    saleBtn.setOnAction(event -> openDepartment("SALE"));

    HBox actions = new HBox(12, ladiesBtn, menBtn, saleBtn);
    actions.setAlignment(Pos.CENTER_LEFT);

    VBox hero = new VBox(12, eyebrow, title, subtitle, actions);
    hero.getStyleClass().add("hm-hero");
    return hero;
  }

  private VBox buildDepartmentShowcase() {
    Label heading = new Label("Shop by department");
    heading.getStyleClass().add("section-title");
    departmentGrid.getChildren().clear();

    for (StoreDepartment department : registry.nonSaleDepartments()) {
      Label name = new Label(department.displayName());
      name.getStyleClass().add("department-card-title");

      Label group = new Label(department.kaggleIndexGroup());
      group.getStyleClass().add("eyebrow");

      Label tagline = new Label(department.tagline());
      tagline.getStyleClass().add("department-card-sub");
      tagline.setWrapText(true);

      VBox card = new VBox(6, group, name, tagline);
      card.getStyleClass().add("department-card");
      card.setPrefWidth(205);
      card.setMinWidth(180);
      card.setOnMouseClicked(
          event -> applyExternalFilter(
              department.displayName(), department.defaultFilter(liveCategories)));
      departmentGrid.getChildren().add(card);
    }

    return new VBox(10, heading, departmentGrid);
  }

  private HBox buildSpotlightRow() {
    EditorialCampaign newCampaign = new EditorialCampaign(
        "NEW COLLECTIONS",
        "Fresh seasonal arrivals across Ladies, Men & Divided",
        "Tailored outerwear, everyday knits, and signature essentials.",
        "Shop New Arrivals",
        "spotlight-card-dark",
        true);

    EditorialCampaign saleCampaign = registry
        .findByCode("SALE")
        .map(StoreDepartment::spotlightCampaign)
        .orElse(
            new EditorialCampaign(
                "SEASONAL SALE",
                "Selected styles across all departments",
                "Explore markdown essentials while stocks last.",
                "Explore Sale",
                "spotlight-card-warm",
                false));

    VBox newCard = buildSpotlightCard(
        newCampaign,
        () -> applyExternalFilter(
            "New Collections",
            new CatalogFilter("", null, null, null, null, null, null, "NEWEST")));

    VBox saleCard = buildSpotlightCard(
        saleCampaign,
        () -> openDepartment("SALE"));

    HBox.setHgrow(newCard, Priority.ALWAYS);
    HBox.setHgrow(saleCard, Priority.ALWAYS);

    HBox row = new HBox(18, newCard, saleCard);
    row.getStyleClass().add("spotlight-row");
    return row;
  }

  private static VBox buildSpotlightCard(EditorialCampaign campaign, Runnable action) {
    Label eyebrow = new Label(campaign.eyebrow());
    eyebrow.getStyleClass().add(campaign.darkSurface() ? "hm-hero-eyebrow" : "eyebrow");

    Label title = new Label(campaign.title());
    title.getStyleClass().add(campaign.darkSurface() ? "spotlight-title-light" : "spotlight-title");
    title.setWrapText(true);

    Label subtitle = new Label(campaign.subtitle());
    subtitle.getStyleClass().add(campaign.darkSurface() ? "hm-hero-subtitle" : "muted");
    subtitle.setWrapText(true);

    Button cta = new Button(campaign.ctaLabel());
    cta.getStyleClass().add(campaign.darkSurface() ? "hero-cta-light" : "primary-button");
    cta.setOnAction(event -> action.run());

    VBox card = new VBox(10, eyebrow, title, subtitle, cta);
    card.getStyleClass().add(campaign.styleClass());
    card.setMaxWidth(Double.MAX_VALUE);
    return card;
  }

  private void openDepartment(String code) {
    registry
        .findByCode(code)
        .ifPresent(
            dept -> applyExternalFilter(dept.displayName(), dept.defaultFilter(liveCategories)));
  }

  private void buildRailHeader(
      VBox section,
      String headingText,
      String subtitleText,
      Runnable onViewAll,
      FlowPane grid) {
    Label title = new Label(headingText);
    title.getStyleClass().add("section-title");
    Label subtitle = new Label(subtitleText);
    subtitle.getStyleClass().add("rail-subtitle");

    Button viewAllBtn = new Button("View all →");
    viewAllBtn.getStyleClass().add("link-button");
    viewAllBtn.setOnAction(event -> onViewAll.run());

    HBox header = new HBox(12, new VBox(2, title, subtitle), UiHelpers.spacer(), viewAllBtn);
    header.setAlignment(Pos.CENTER_LEFT);
    header.getStyleClass().add("rail-header");

    section.getChildren().setAll(header, grid);
    section.setVisible(false);
    section.setManaged(false);
  }

  private void renderEditorialRail(
      VBox section,
      FlowPane grid,
      CatalogPage page,
      String surfaceKey,
      String reasonBadge) {
    grid.getChildren().clear();
    List<ArticleSummary> items = page == null || page.items() == null ? List.of() : page.items();
    if (items.isEmpty()) {
      hideSection(section);
      return;
    }
    List<String> ids = new ArrayList<>();
    for (ArticleSummary article : items) {
      ids.add(article.articleId());
      grid.getChildren()
          .add(
              ProductCard.recommendationCard(
                  article,
                  reasonBadge,
                  state,
                  a -> onOpenArticle.accept(a, null),
                  onToggleFavorite));
    }
    tracker.trackImpressions(surfaceKey, ids, null);
    section.setVisible(true);
    section.setManaged(true);
  }

  private static void hideSection(VBox section) {
    section.setVisible(false);
    section.setManaged(false);
  }

  private void renderCategoryTiles(List<Category> categories) {
    categoriesStrip.getChildren().clear();
    if (categories == null || categories.isEmpty()) {
      hideSection(categoriesSection);
      return;
    }
    for (Category category : categories) {
      Button tile = new Button(category.name());
      tile.getStyleClass().add("category-tile");
      tile.setOnAction(
          event -> applyExternalFilter(
              "Category · " + category.name(),
              new CatalogFilter("", category.categoryId(), null, null, null, null, null, null)));
      categoriesStrip.getChildren().add(tile);
    }
    categoriesSection.setVisible(true);
    categoriesSection.setManaged(true);
  }

  private VBox buildFilterBar() {
    categoryBox.getItems().setAll(ALL_CATEGORIES);
    categoryBox.setValue(ALL_CATEGORIES);
    categoryBox.setPrefWidth(170);

    sortBox.getItems().setAll(SORT_OPTIONS);
    sortBox.setValue(SORT_OPTIONS.getFirst());
    sortBox.setPrefWidth(175);

    colorBox.getItems().clear();
    colorBox.getItems().add(ALL_COLORS);
    colorBox.getItems().addAll(registry.kaggleColors());
    colorBox.setValue(ALL_COLORS);
    colorBox.setEditable(true);
    colorBox.setPrefWidth(135);

    brandField.setPromptText("Brand");
    brandField.setPrefWidth(115);
    sizeField.setPromptText("Size (M, 104 cm…)");
    sizeField.setPrefWidth(120);
    minPriceField.setPromptText("Min ₫");
    minPriceField.setPrefWidth(90);
    maxPriceField.setPromptText("Max ₫");
    maxPriceField.setPrefWidth(90);

    Button applyButton = new Button("Apply");
    applyButton.getStyleClass().add("primary-button");
    applyButton.disableProperty().bind(state.busyProperty());
    applyButton.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });

    Button clearButton = new Button("Clear");
    clearButton.getStyleClass().add("quiet-button");
    clearButton.disableProperty().bind(state.busyProperty());
    clearButton.setOnAction(
        event -> {
          activeQuery = "";
          customCollectionHeading = null;
          resetFilterControls();
          applyFilters(false);
        });

    brandField.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    sizeField.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    minPriceField.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    maxPriceField.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    categoryBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    sortBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    colorBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });

    FlowPane controls = new FlowPane(
        10,
        10,
        categoryBox,
        sortBox,
        colorBox,
        brandField,
        sizeField,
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
    categoryBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
  }

  private void syncFilterControls(CatalogFilter target) {
    categoryBox.setOnAction(null);
    sortBox.setOnAction(null);
    colorBox.setOnAction(null);

    Category matchedCategory = ALL_CATEGORIES;
    if (target.categoryId() != null) {
      matchedCategory = categoryBox.getItems().stream()
          .filter(c -> target.categoryId().equals(c.categoryId()))
          .findFirst()
          .orElse(ALL_CATEGORIES);
    }
    categoryBox.setValue(matchedCategory);

    SortOption matchedSort = SORT_OPTIONS.getFirst();
    if (target.sort() != null) {
      matchedSort = SORT_OPTIONS.stream()
          .filter(s -> target.sort().equals(s.code()))
          .findFirst()
          .orElse(SORT_OPTIONS.getFirst());
    }
    sortBox.setValue(matchedSort);

    colorBox.setValue(
        target.color() == null || target.color().isBlank() ? ALL_COLORS : target.color());
    brandField.setText(target.brand() == null ? "" : target.brand());
    sizeField.setText(target.size() == null ? "" : target.size());
    minPriceField.setText(target.minPrice() == null ? "" : target.minPrice().toPlainString());
    maxPriceField.setText(target.maxPrice() == null ? "" : target.maxPrice().toPlainString());
    hideFilterError();

    categoryBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    sortBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    colorBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
  }

  private void resetFilterControls() {
    categoryBox.setOnAction(null);
    sortBox.setOnAction(null);
    colorBox.setOnAction(null);
    categoryBox.setValue(ALL_CATEGORIES);
    sortBox.setValue(SORT_OPTIONS.getFirst());
    colorBox.setValue(ALL_COLORS);
    brandField.clear();
    sizeField.clear();
    minPriceField.clear();
    maxPriceField.clear();
    hideFilterError();
    categoryBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    sortBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
    colorBox.setOnAction(event -> {
      customCollectionHeading = null;
      applyFilters(false);
    });
  }

  private void applyFilters(boolean scrollToCollection) {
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
    String selectedColor = selectedColorValue();

    activeFilter = new CatalogFilter(
        activeQuery,
        selectedCategory == null ? null : selectedCategory.categoryId(),
        blankToNull(brandField.getText()),
        minPrice,
        maxPrice,
        blankToNull(sizeField.getText()),
        selectedColor,
        selectedSort == null ? null : selectedSort.code());

    updateCollectionHeader();

    tasks.run(
        "Loading products…",
        () -> catalogApi.listArticles(activeFilter, null, PAGE_SIZE),
        page -> {
          showCatalog(page, false);
          if (scrollToCollection) {
            Platform.runLater(() -> scrollToNode(collectionSection));
          }
        },
        exception -> {
          if (exception instanceof ApiException apiEx
              && "INVALID_PRICE_RANGE".equals(apiEx.code())) {
            showFilterError(apiEx.friendlyMessage());
          } else {
            state.setError(tasks.describeError(exception));
          }
        });
  }

  private String selectedColorValue() {
    String raw = colorBox.getEditor().isVisible() ? colorBox.getEditor().getText() : colorBox.getValue();
    if (raw == null || raw.isBlank() || ALL_COLORS.equalsIgnoreCase(raw.strip())) {
      raw = colorBox.getValue();
    }
    if (raw == null || raw.isBlank() || ALL_COLORS.equalsIgnoreCase(raw.strip())) {
      return null;
    }
    return raw.strip();
  }

  private void updateCollectionHeader() {
    collectionTitle.setText(
        customCollectionHeading != null && !customCollectionHeading.isBlank()
            ? customCollectionHeading
            : "Shop the collection");

    activeChipsBar.getChildren().clear();
    if (activeQuery != null && !activeQuery.isBlank()) {
      addFilterChip("Search: " + activeQuery);
    }
    Category cat = categoryBox.getValue();
    if (cat != null && cat.categoryId() != null) {
      addFilterChip("Category: " + cat.name());
    }
    if (activeFilter.brand() != null) {
      addFilterChip("Brand: " + activeFilter.brand());
    }
    if (activeFilter.size() != null) {
      addFilterChip("Size: " + activeFilter.size());
    }
    if (activeFilter.color() != null) {
      addFilterChip("Color: " + activeFilter.color());
    }
    if (activeFilter.minPrice() != null) {
      addFilterChip("Min: " + activeFilter.minPrice().toPlainString() + " ₫");
    }
    if (activeFilter.maxPrice() != null) {
      addFilterChip("Max: " + activeFilter.maxPrice().toPlainString() + " ₫");
    }
    if (activeFilter.sort() != null) {
      SortOption sort = sortBox.getValue();
      addFilterChip("Sort: " + (sort == null ? activeFilter.sort() : sort.label()));
    }

    boolean hasChips = !activeChipsBar.getChildren().isEmpty();
    if (hasChips) {
      Button resetAll = new Button("Reset all");
      resetAll.getStyleClass().add("link-button");
      resetAll.setOnAction(event -> {
        activeQuery = "";
        customCollectionHeading = null;
        resetFilterControls();
        applyFilters(false);
      });
      activeChipsBar.getChildren().add(resetAll);
    }
    activeChipsBar.setVisible(hasChips);
    activeChipsBar.setManaged(hasChips);
  }

  private void addFilterChip(String text) {
    Label chip = new Label(text);
    chip.getStyleClass().add("filter-chip");
    activeChipsBar.getChildren().add(chip);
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
            applyFilters(false);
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

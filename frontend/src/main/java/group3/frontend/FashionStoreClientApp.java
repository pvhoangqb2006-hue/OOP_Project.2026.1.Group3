package group3.frontend;

import group3.frontend.api.ApiClient;
import group3.frontend.api.ApiClient.ArticleDetail;
import group3.frontend.api.ApiClient.ArticleSummary;
import group3.frontend.api.ApiClient.CatalogPage;
import group3.frontend.api.ApiClient.RecommendationItem;
import group3.frontend.api.ApiClient.Recommendations;
import group3.frontend.api.ApiException;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/** JavaFX storefront slice backed by the Fashion Store REST API. */
public final class FashionStoreClientApp extends Application {
  private static final String DEFAULT_API_URL = "http://localhost:8080";
  private static final int PAGE_SIZE = 12;

  private final ExecutorService apiExecutor =
      Executors.newSingleThreadExecutor(
          runnable -> {
            Thread thread = new Thread(runnable, "fashion-store-api");
            thread.setDaemon(true);
            return thread;
          });
  private final List<ArticleSummary> displayedArticles = new ArrayList<>();
  private final FlowPane productGrid = new FlowPane(18, 18);
  private final FlowPane recommendationGrid = new FlowPane(14, 14);
  private final TextField searchField = new TextField();
  private final Button searchButton = new Button("Search");
  private final Button loadMoreButton = new Button("Load more");
  private final Button retryButton = new Button("Connect / reload");
  private final Label statusLabel = new Label("Connecting to the store…");
  private final Label recommendationStatus = new Label();
  private final Label sessionLabel = new Label("Guest session");
  private ApiClient api;
  private String activeQuery = "";
  private String nextCursor;

  @Override
  public void start(Stage stage) {
    api = new ApiClient(apiBaseUri());
    BorderPane page = new BorderPane();
    page.getStyleClass().add("page");
    page.setTop(buildHeader());
    page.setCenter(buildStorefront());

    Scene scene = new Scene(page, 1180, 820);
    scene.getStylesheets().add(getClass().getResource("/styles.css").toExternalForm());
    stage.setTitle("Fashion Store");
    stage.setMinWidth(760);
    stage.setMinHeight(620);
    stage.setScene(scene);
    stage.show();
    bootstrapAndLoad();
  }

  @Override
  public void stop() {
    apiExecutor.shutdownNow();
  }

  private VBox buildHeader() {
    Label brand = new Label("FASHION STORE");
    brand.getStyleClass().add("brand");
    Label tagline = new Label("Find your everyday favorite.");
    tagline.getStyleClass().add("muted");

    HBox masthead = new HBox(18, brand, tagline, spacer(), sessionLabel);
    masthead.setAlignment(Pos.CENTER_LEFT);
    masthead.setPadding(new Insets(22, 38, 18, 38));

    searchField.setPromptText("Search products, brands, categories…");
    searchField.setOnAction(event -> search());
    searchButton.getStyleClass().add("primary-button");
    searchButton.setOnAction(event -> search());
    retryButton.getStyleClass().add("quiet-button");
    retryButton.setOnAction(event -> bootstrapAndLoad());
    HBox searchBar = new HBox(10, searchField, searchButton, retryButton);
    searchBar.setAlignment(Pos.CENTER);
    searchBar.setMaxWidth(900);
    HBox.setHgrow(searchField, Priority.ALWAYS);

    statusLabel.getStyleClass().add("status");
    HBox status = new HBox(statusLabel, spacer());
    status.setAlignment(Pos.CENTER_LEFT);
    status.setMaxWidth(900);
    status.setPadding(new Insets(10, 0, 2, 0));

    VBox header = new VBox(4, masthead, searchBar, status, new Separator());
    header.getStyleClass().add("header");
    header.setPadding(new Insets(0, 38, 0, 38));
    return header;
  }

  private ScrollPane buildStorefront() {
    Label heroEyebrow = new Label("THE NEW SEASON");
    heroEyebrow.getStyleClass().add("eyebrow");
    Label heroTitle = new Label("Pieces to make your own.");
    heroTitle.getStyleClass().add("hero-title");
    Label heroText = new Label("Explore the collection, then open a piece for details.");
    heroText.getStyleClass().add("muted");
    VBox hero = new VBox(8, heroEyebrow, heroTitle, heroText);
    hero.getStyleClass().add("hero");

    Label recommendationsTitle = new Label("Picked for you");
    recommendationsTitle.getStyleClass().add("section-title");
    recommendationStatus.getStyleClass().add("muted");
    recommendationGrid.setPrefWrapLength(850);
    VBox recommendations = new VBox(10, recommendationsTitle, recommendationStatus, recommendationGrid);

    Label productsTitle = new Label("Shop the collection");
    productsTitle.getStyleClass().add("section-title");
    productGrid.setPrefWrapLength(1050);
    productGrid.setAlignment(Pos.TOP_LEFT);
    loadMoreButton.getStyleClass().add("quiet-button");
    loadMoreButton.setVisible(false);
    loadMoreButton.setManaged(false);
    loadMoreButton.setOnAction(event -> loadNextPage());
    VBox products = new VBox(16, productsTitle, productGrid, loadMoreButton);

    VBox content = new VBox(30, hero, recommendations, products);
    content.setPadding(new Insets(28, 38, 50, 38));
    ScrollPane scroll = new ScrollPane(content);
    scroll.setFitToWidth(true);
    scroll.getStyleClass().add("store-scroll");
    return scroll;
  }

  private void bootstrapAndLoad() {
    setBusy(true, "Starting guest session…");
    runApi(
        () -> {
          ApiClient.SessionResponse session = api.bootstrapSession();
          CatalogPage page = api.listArticles("", null, PAGE_SIZE);
          return new InitialStoreData(session, page);
        },
        data -> {
          sessionLabel.setText(data.session().authenticated() ? "Signed in" : "Guest session");
          showCatalog(data.catalog(), false);
          setBusy(false, data.catalog().items().isEmpty() ? "No products found." : "Store is ready.");
          loadRecommendations();
        });
  }

  private void loadRecommendations() {
    recommendationStatus.setText("Loading recommendations…");
    runApi(
        () -> api.getHomeRecommendations(4),
        this::showRecommendations,
        exception -> recommendationStatus.setText("Recommendations are temporarily unavailable."));
  }

  private void search() {
    activeQuery = searchField.getText().strip();
    setBusy(true, activeQuery.isEmpty() ? "Loading the collection…" : "Searching…");
    runApi(
        () -> api.listArticles(activeQuery, null, PAGE_SIZE),
        page -> {
          showCatalog(page, false);
          setBusy(false, page.items().isEmpty() ? "No products match your search." : "Search complete.");
        });
  }

  private void loadNextPage() {
    if (nextCursor == null) {
      return;
    }
    loadMoreButton.setDisable(true);
    setBusy(true, "Loading more products…");
    runApi(
        () -> api.listArticles(activeQuery, nextCursor, PAGE_SIZE),
        page -> {
          showCatalog(page, true);
          loadMoreButton.setDisable(false);
          setBusy(false, "More products loaded.");
        });
  }

  private void showCatalog(CatalogPage page, boolean append) {
    if (!append) {
      displayedArticles.clear();
      productGrid.getChildren().clear();
    }
    displayedArticles.addAll(page.items());
    page.items().forEach(article -> productGrid.getChildren().add(productCard(article)));
    nextCursor = page.nextCursor();
    loadMoreButton.setVisible(nextCursor != null);
    loadMoreButton.setManaged(nextCursor != null);
    loadMoreButton.setDisable(false);
  }

  private void showRecommendations(Recommendations recommendations) {
    recommendationGrid.getChildren().clear();
    List<RecommendationItem> items = recommendations.items();
    if (items == null || items.isEmpty()) {
      recommendationStatus.setText("Browse the collection to discover more.");
      return;
    }
    recommendationStatus.setText(
        recommendations.fallback()
            ? "Popular pieces for this visit"
            : "A few ideas based on this visit");
    items.stream()
        .map(RecommendationItem::article)
        .filter(article -> article != null)
        .forEach(
            article ->
                recommendationGrid
                    .getChildren()
                    .add(productCard(article, "recommendation-card")));
  }

  private VBox productCard(ArticleSummary article) {
    return productCard(article, "product-card");
  }

  private VBox productCard(ArticleSummary article, String styleClass) {
    ImageView image = imageView(article.imageUrl(), 220, 250);
    Label title = new Label(article.title());
    title.getStyleClass().add("product-title");
    title.setWrapText(true);
    Label price =
        new Label(article.price() == null ? "Price unavailable" : article.price().display());
    price.getStyleClass().add("product-price");
    Label availability =
        new Label(article.purchasable() ? "In stock" : "Currently unavailable");
    availability.getStyleClass().add(article.purchasable() ? "availability" : "muted");

    VBox card = new VBox(9, image, title, price, availability);
    card.getStyleClass().add(styleClass);
    card.setPrefWidth(220);
    card.setMinWidth(190);
    card.setOnMouseClicked(event -> openDetails(article));
    return card;
  }

  private void openDetails(ArticleSummary article) {
    setBusy(true, "Loading product details…");
    runApi(
        () -> api.getArticle(article.articleId()),
        detail -> {
          setBusy(false, "Store is ready.");
          showDetails(detail);
        });
  }

  private void showDetails(ArticleDetail detail) {
    Dialog<Void> dialog = new Dialog<>();
    dialog.setTitle(detail.title());
    dialog.getDialogPane().getButtonTypes().clear();

    ImageView image = imageView(detail.imageUrl() != null ? detail.imageUrl() : firstImage(detail.images()), 380, 430);
    Label brand = new Label(nonBlank(detail.brand(), "Fashion Store"));
    brand.getStyleClass().add("eyebrow");
    Label title = new Label(detail.title());
    title.getStyleClass().add("detail-title");
    Label price = new Label(detail.price() == null ? "Price unavailable" : detail.price().display());
    price.getStyleClass().add("detail-price");
    Label description = new Label(nonBlank(detail.description(), "No product description available."));
    description.setWrapText(true);
    Label category = new Label(detail.category() == null ? "" : "Category · " + detail.category().name());
    category.getStyleClass().add("muted");
    Label stock = new Label(detail.purchasable() ? "Available to purchase" : "Currently unavailable");
    stock.getStyleClass().add(detail.purchasable() ? "availability" : "muted");

    VBox variantList = new VBox(8);
    if (detail.skus() != null && !detail.skus().isEmpty()) {
      Label variantsHeading = new Label("Sizes and colors");
      variantsHeading.getStyleClass().add("section-subtitle");
      variantList.getChildren().add(variantsHeading);
      detail.skus().forEach(
          sku -> {
            String variant =
                String.format(
                    "%s · %s — %s (%d available)",
                    nonBlank(sku.size(), "One size"),
                    nonBlank(sku.color(), "Color not specified"),
                    nonBlank(sku.availability(), "UNKNOWN").replace('_', ' ').toLowerCase(Locale.ROOT),
                    sku.availableQuantity());
            variantList.getChildren().add(new Label(variant));
          });
    }
    VBox text = new VBox(14, brand, title, price, category, description, stock, variantList);
    text.setPrefWidth(340);
    HBox details = new HBox(24, image, text);
    details.setPadding(new Insets(18));
    dialog.getDialogPane().setContent(details);
    dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
    dialog.getDialogPane().setPrefWidth(820);
    dialog.showAndWait();
  }

  private ImageView imageView(String imageUrl, double width, double height) {
    ImageView view = new ImageView();
    view.setFitWidth(width);
    view.setFitHeight(height);
    view.setPreserveRatio(false);
    view.getStyleClass().add("product-image");
    if (imageUrl != null && !imageUrl.isBlank()) {
      try {
        Image image = new Image(URI.create(imageUrl).toString(), width, height, false, true, true);
        view.setImage(image);
      } catch (IllegalArgumentException exception) {
        view.setAccessibleText("Product image is unavailable");
      }
    } else {
      view.setAccessibleText("No product image");
    }
    return view;
  }

  private <T> void runApi(ApiCall<T> call, java.util.function.Consumer<T> success) {
    runApi(call, success, exception -> setBusy(false, errorMessage(exception)));
  }

  private <T> void runApi(
      ApiCall<T> call,
      java.util.function.Consumer<T> success,
      java.util.function.Consumer<Exception> failure) {
    apiExecutor.submit(
        () -> {
          try {
            T result = call.run();
            Platform.runLater(() -> success.accept(result));
          } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            Platform.runLater(
                () -> failure.accept(new IOException("Request was interrupted.", exception)));
          } catch (IOException | RuntimeException exception) {
            Platform.runLater(() -> failure.accept(exception));
          }
        });
  }

  private String errorMessage(Exception exception) {
    if (exception instanceof ApiException apiException) {
      return apiException.getMessage();
    }
    if (exception instanceof HttpTimeoutException) {
      return "The backend request timed out. Check that the backend is running, then retry.";
    }
    return "Could not reach the backend. Check that it is running at " + api.baseUri() + ".";
  }

  private void setBusy(boolean busy, String message) {
    statusLabel.setText(message);
    searchButton.setDisable(busy);
    retryButton.setDisable(busy);
    loadMoreButton.setDisable(busy);
    if (busy) {
      statusLabel.setGraphic(new ProgressIndicator(0.55));
    } else {
      statusLabel.setGraphic(null);
    }
  }

  private static String firstImage(List<String> images) {
    return images == null || images.isEmpty() ? null : images.getFirst();
  }

  private static String nonBlank(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value;
  }

  private static Region spacer() {
    Region region = new Region();
    HBox.setHgrow(region, Priority.ALWAYS);
    return region;
  }

  private static URI apiBaseUri() {
    String configured = System.getenv().getOrDefault("FASHION_API_BASE_URL", DEFAULT_API_URL);
    try {
      return new URI(configured);
    } catch (URISyntaxException exception) {
      throw new IllegalArgumentException("Invalid FASHION_API_BASE_URL", exception);
    }
  }

  private interface ApiCall<T> {
    T run() throws IOException, InterruptedException;
  }

  private record InitialStoreData(ApiClient.SessionResponse session, CatalogPage catalog) {}

  public static void main(String[] args) {
    launch(args);
  }
}

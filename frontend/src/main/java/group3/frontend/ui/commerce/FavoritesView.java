package group3.frontend.ui.commerce;

import group3.frontend.api.EngagementApi;
import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.ui.components.ProductCard;
import group3.frontend.ui.components.UiHelpers;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public final class FavoritesView extends ScrollPane {
  private final EngagementApi engagementApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final Consumer<ArticleSummary> onOpenArticle;
  private final Consumer<ArticleSummary> onToggleFavorite;
  private final Runnable onBrowseShop;

  private final FlowPane grid = new FlowPane(18, 18);
  private final VBox emptyState = new VBox(12);
  private final Label subtitle = new Label();

  public FavoritesView(
      EngagementApi engagementApi,
      AppState state,
      ApiTaskRunner tasks,
      Consumer<ArticleSummary> onOpenArticle,
      Consumer<ArticleSummary> onToggleFavorite,
      Runnable onBrowseShop) {
    this.engagementApi = Objects.requireNonNull(engagementApi, "engagementApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.onOpenArticle = Objects.requireNonNull(onOpenArticle, "onOpenArticle");
    this.onToggleFavorite = Objects.requireNonNull(onToggleFavorite, "onToggleFavorite");
    this.onBrowseShop = Objects.requireNonNull(onBrowseShop, "onBrowseShop");

    Label heading = new Label("Favorites");
    heading.getStyleClass().add("hero-title");
    subtitle.getStyleClass().add("muted");

    Button refreshButton = new Button("Refresh");
    refreshButton.getStyleClass().add("quiet-button");
    refreshButton.disableProperty().bind(state.busyProperty());
    refreshButton.setOnAction(event -> refresh());

    HBox headerRow =
        new HBox(12, new VBox(4, heading, subtitle), UiHelpers.spacer(), refreshButton);
    headerRow.setAlignment(Pos.CENTER_LEFT);

    Label emptyTitle = new Label("No saved pieces yet.");
    emptyTitle.getStyleClass().add("section-subtitle");
    Label emptyHint =
        new Label("Tap the heart on any item while browsing to keep it here for later.");
    emptyHint.getStyleClass().add("muted");
    Button browseButton = new Button("Explore the collection");
    browseButton.getStyleClass().add("primary-button");
    browseButton.setOnAction(event -> onBrowseShop.run());
    emptyState.getChildren().addAll(emptyTitle, emptyHint, browseButton);
    emptyState.getStyleClass().add("card");
    emptyState.setAlignment(Pos.CENTER_LEFT);
    emptyState.setVisible(false);
    emptyState.setManaged(false);

    grid.setAlignment(Pos.TOP_LEFT);

    VBox content = new VBox(22, headerRow, emptyState, grid);
    content.setPadding(new Insets(28, 38, 50, 38));

    setContent(content);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");

    viewportBoundsProperty()
        .addListener(
            (obs, oldBounds, bounds) -> {
              if (bounds != null && bounds.getWidth() > 120) {
                grid.setPrefWrapLength(Math.max(400, bounds.getWidth() - 80));
              }
            });
  }

  public void refresh() {
    tasks.run(
        "Loading favorites…",
        engagementApi::listFavorites,
        page -> {
          List<ArticleSummary> items =
              page == null || page.items() == null ? List.of() : page.items();
          state.applyFavorites(items);
          render(items);
        });
  }

  private void render(List<ArticleSummary> items) {
    grid.getChildren().clear();
    boolean empty = items.isEmpty();
    subtitle.setText(
        empty
            ? "Save items to revisit or add to your cart anytime."
            : items.size() + (items.size() == 1 ? " saved piece" : " saved pieces"));
    emptyState.setVisible(empty);
    emptyState.setManaged(empty);

    items.forEach(
        article ->
            grid.getChildren()
                .add(
                    ProductCard.catalogCard(
                        article,
                        state,
                        onOpenArticle,
                        item -> {
                          onToggleFavorite.accept(item);
                          refreshAfterToggle();
                        })));
  }

  private void refreshAfterToggle() {
    tasks.runSilent(
        engagementApi::listFavorites,
        page -> {
          List<ArticleSummary> items =
              page == null || page.items() == null ? List.of() : page.items();
          state.applyFavorites(items);
          render(items);
        },
        ignored -> {});
  }
}

package group3.frontend.ui.components;

import group3.frontend.api.dto.CatalogDtos.ArticleSummary;
import group3.frontend.state.AppState;
import java.util.function.Consumer;
import javafx.collections.SetChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public final class ProductCard extends VBox {
  public ProductCard(
      ArticleSummary article,
      String styleClass,
      double imageWidth,
      double imageHeight,
      String reasonCode,
      AppState state,
      Consumer<ArticleSummary> onOpen,
      Consumer<ArticleSummary> onToggleFavorite) {
    super(8);
    StackPane image = UiHelpers.productImageFrame(article.imageUrl(), imageWidth, imageHeight);

    StackPane mediaWrapper = new StackPane(image);
    mediaWrapper.setAlignment(Pos.TOP_RIGHT);

    if (onToggleFavorite != null && state != null) {
      Button favButton = new Button();
      favButton.getStyleClass().add("favorite-icon-button");
      updateFavoriteButton(favButton, state.isFavorite(article.articleId()));
      favButton.setOnAction(
          event -> {
            event.consume();
            onToggleFavorite.accept(article);
          });
      state
          .favoriteIds()
          .addListener(
              (SetChangeListener<String>)
                  change -> updateFavoriteButton(favButton, state.isFavorite(article.articleId())));
      StackPane.setMargin(favButton, new Insets(8, 8, 0, 0));
      mediaWrapper.getChildren().add(favButton);
    }

    getChildren().add(mediaWrapper);

    String reasonText = UiHelpers.formatReasonCode(reasonCode);
    if (reasonText != null) {
      Label reasonBadge = new Label(reasonText);
      reasonBadge.getStyleClass().add("reason-badge");
      getChildren().add(reasonBadge);
    }

    Label title = new Label(article.title());
    title.getStyleClass().add("product-title");
    title.setWrapText(true);
    Label price =
        new Label(article.price() == null ? "Price unavailable" : article.price().display());
    price.getStyleClass().add("product-price");
    Label availability =
        new Label(article.purchasable() ? "In stock" : "Currently unavailable");
    availability.getStyleClass().add(article.purchasable() ? "availability" : "muted");

    getChildren().addAll(title, price, availability);
    getStyleClass().add(styleClass);
    setPrefWidth(imageWidth + 20);
    setMinWidth(Math.min(185, imageWidth + 20));
    setOnMouseClicked(event -> onOpen.accept(article));
  }

  public static ProductCard catalogCard(
      ArticleSummary article,
      AppState state,
      Consumer<ArticleSummary> onOpen,
      Consumer<ArticleSummary> onToggleFavorite) {
    return new ProductCard(
        article, "product-card", 210, 240, null, state, onOpen, onToggleFavorite);
  }

  public static ProductCard recommendationCard(
      ArticleSummary article,
      String reasonCode,
      AppState state,
      Consumer<ArticleSummary> onOpen,
      Consumer<ArticleSummary> onToggleFavorite) {
    return new ProductCard(
        article, "recommendation-card", 165, 180, reasonCode, state, onOpen, onToggleFavorite);
  }

  private static void updateFavoriteButton(Button button, boolean active) {
    button.setText(active ? "♥" : "♡");
    button.getStyleClass().remove("favorite-icon-active");
    if (active) {
      button.getStyleClass().add("favorite-icon-active");
    }
  }
}

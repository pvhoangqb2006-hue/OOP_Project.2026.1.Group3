package group3.frontend.ui;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;

public abstract class BasePageView extends ScrollPane {
  protected BasePageView() {
    setFitToWidth(true);
    getStyleClass().add("store-scroll");
    viewportBoundsProperty()
        .addListener(
            (obs, oldBounds, bounds) -> {
              if (bounds != null && bounds.getWidth() > 120) {
                onViewportWidthChanged(Math.max(400, bounds.getWidth() - 80));
              }
            });
  }

  protected void onViewportWidthChanged(double wrapWidth) {}

  public final void scrollToTop() {
    Platform.runLater(() -> setVvalue(0));
  }

  protected final void scrollToNode(Node target) {
    if (getContent() == null || target == null) {
      return;
    }
    Bounds contentBounds = getContent().getLayoutBounds();
    Bounds viewportBounds = getViewportBounds();
    double maxScroll = contentBounds.getHeight() - viewportBounds.getHeight();
    if (maxScroll <= 0) {
      setVvalue(0);
      return;
    }
    double targetY = target.getBoundsInParent().getMinY();
    setVvalue(Math.max(0, Math.min(1, targetY / maxScroll)));
  }
}

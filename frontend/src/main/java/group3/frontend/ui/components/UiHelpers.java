package group3.frontend.ui.components;

import java.net.URI;
import java.util.regex.Pattern;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

public final class UiHelpers {
  private static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
  private static final Pattern PHONE_PATTERN = Pattern.compile("^0\\d{9}$");
  public static final int MIN_PASSWORD_LENGTH = 6;

  private UiHelpers() {
  }

  public static Region spacer() {
    Region region = new Region();
    HBox.setHgrow(region, Priority.ALWAYS);
    return region;
  }

  public static String nonBlank(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value;
  }

  public static ProgressIndicator compactSpinner() {
    ProgressIndicator spinner = new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS);
    spinner.setPrefSize(16, 16);
    spinner.setMaxSize(16, 16);
    spinner.getStyleClass().add("compact-spinner");
    return spinner;
  }

  public static StackPane productImageFrame(String imageUrl, double width, double height) {
    StackPane frame = new StackPane();
    frame.setPrefSize(width, height);
    frame.setMinSize(width, height);
    frame.setMaxSize(width, height);
    frame.setAlignment(Pos.CENTER);
    frame.getStyleClass().add("product-image");

    Label placeholder = new Label("No image");
    placeholder.getStyleClass().add("image-placeholder");
    frame.getChildren().add(placeholder);

    if (imageUrl != null && !imageUrl.isBlank()) {
      try {
        Image image = new Image(URI.create(imageUrl).toString(), width, height, true, true, true);
        ImageView view = new ImageView(image);
        view.setFitWidth(width);
        view.setFitHeight(height);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        Rectangle clip = new Rectangle(width, height);
        clip.setArcWidth(6);
        clip.setArcHeight(6);
        frame.setClip(clip);
        image
            .errorProperty()
            .addListener(
                (obs, wasError, isError) -> {
                  if (Boolean.TRUE.equals(isError)) {
                    placeholder.setVisible(true);
                    view.setVisible(false);
                  }
                });
        image
            .progressProperty()
            .addListener(
                (obs, oldVal, progress) -> {
                  if (progress.doubleValue() >= 1.0 && !image.isError()) {
                    placeholder.setVisible(false);
                  }
                });
        frame.getChildren().add(view);
      } catch (IllegalArgumentException ignored) {
        placeholder.setText("Image unavailable");
      }
    }
    return frame;
  }

  public static String validateEmail(String email) {
    if (email == null || email.isBlank()) {
      return "Email is required.";
    }
    if (!EMAIL_PATTERN.matcher(email.trim()).matches()) {
      return "Please enter a valid email address.";
    }
    return null;
  }

  public static String validatePhone(String phone) {
    if (phone == null || phone.isBlank()) {
      return "Phone number is required.";
    }
    if (!PHONE_PATTERN.matcher(phone.trim()).matches()) {
      return "Phone must be 10 digits starting with 0 (e.g. 0901000003).";
    }
    return null;
  }

  public static String validatePassword(String password) {
    if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
      return "Password must be at least " + MIN_PASSWORD_LENGTH + " characters.";
    }
    return null;
  }

  public static String formatReasonCode(String reasonCode) {
    if (reasonCode == null || reasonCode.isBlank()) {
      return null;
    }
    return switch (reasonCode.toUpperCase(java.util.Locale.ROOT)) {
      case "POPULAR" -> "Popular";
      case "BOUGHT_TOGETHER" -> "Often bought together";
      case "SIMILAR_CATEGORY" -> "Similar style";
      case "SAME_BRAND" -> "Same brand";
      case "MATCHES_INTEREST" -> "Matches your taste";
      default -> reasonCode.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
    };
  }
}

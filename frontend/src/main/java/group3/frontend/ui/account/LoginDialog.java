package group3.frontend.ui.account;

import group3.frontend.api.AuthApi;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.ui.components.UiHelpers;
import java.util.Objects;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public final class LoginDialog extends ScrollPane {
  private final AuthApi authApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final Runnable onAuthenticated;
  private final Runnable onOpenRegister;
  private final Runnable onCancel;

  private final TextField emailField = new TextField();
  private final PasswordField passwordField = new PasswordField();

  public LoginDialog(
      AuthApi authApi,
      AppState state,
      ApiTaskRunner tasks,
      Runnable onAuthenticated,
      Runnable onOpenRegister,
      Runnable onCancel) {
    this.authApi = Objects.requireNonNull(authApi, "authApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.onAuthenticated = Objects.requireNonNull(onAuthenticated, "onAuthenticated");
    this.onOpenRegister = onOpenRegister;
    this.onCancel = Objects.requireNonNull(onCancel, "onCancel");

    VBox card = buildCard();
    VBox wrapper = new VBox(card);
    wrapper.setAlignment(Pos.TOP_CENTER);
    wrapper.setPadding(new Insets(36, 24, 50, 24));

    setContent(wrapper);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");
  }

  public void focusInitialField() {
    Platform.runLater(emailField::requestFocus);
  }

  private VBox buildCard() {
    Label heading = new Label("Welcome back");
    heading.getStyleClass().add("section-title");
    Label subtitle =
        new Label("Sign in to access your profile, orders, and saved shopping activity.");
    subtitle.getStyleClass().add("muted");
    subtitle.setWrapText(true);

    emailField.setPromptText("you@example.com");
    passwordField.setPromptText("Enter your password");

    Label errorLabel = new Label();
    errorLabel.getStyleClass().add("inline-error");
    errorLabel.setWrapText(true);
    errorLabel.setVisible(false);
    errorLabel.setManaged(false);

    Button submitButton = new Button("Sign in");
    submitButton.getStyleClass().add("primary-button");

    Button cancelButton = new Button("Back to shop");
    cancelButton.getStyleClass().add("quiet-button");
    cancelButton.setOnAction(event -> onCancel.run());

    Runnable submit =
        () -> {
          String email = emailField.getText() == null ? "" : emailField.getText().trim();
          String password = passwordField.getText() == null ? "" : passwordField.getText();
          String validationError = UiHelpers.validateEmail(email);
          if (validationError == null && password.isEmpty()) {
            validationError = "Password is required.";
          }
          if (validationError != null) {
            showError(errorLabel, validationError);
            return;
          }

          hideError(errorLabel);
          setDisabled(true, emailField, passwordField, submitButton, cancelButton);
          submitButton.setText("Signing in…");

          tasks.run(
              "Signing in…",
              () -> authApi.login(email, password),
              response -> {
                state.applyLogin(response.user());
                state.setStatus("Signed in as " + state.displayIdentity() + ".");
                onAuthenticated.run();
              },
              exception -> {
                setDisabled(false, emailField, passwordField, submitButton, cancelButton);
                submitButton.setText("Sign in");
                showError(errorLabel, tasks.describeError(exception));
              });
        };

    submitButton.setOnAction(event -> submit.run());
    emailField.setOnAction(event -> passwordField.requestFocus());
    passwordField.setOnAction(event -> submit.run());

    HBox actions = new HBox(10, UiHelpers.spacer(), cancelButton, submitButton);
    actions.setAlignment(Pos.CENTER_RIGHT);

    VBox card =
        new VBox(
            12,
            heading,
            subtitle,
            fieldGroup("Email", emailField),
            fieldGroup("Password", passwordField),
            errorLabel,
            actions);

    if (onOpenRegister != null) {
      Button switchButton = new Button("New here? Create an account");
      switchButton.getStyleClass().add("link-button");
      switchButton.setOnAction(event -> onOpenRegister.run());
      HBox footer = new HBox(switchButton);
      footer.setAlignment(Pos.CENTER_LEFT);
      card.getChildren().add(footer);
    }

    card.getStyleClass().add("dialog-card");
    card.setPadding(new Insets(26, 28, 24, 28));
    card.setMaxWidth(440);
    return card;
  }

  private static VBox fieldGroup(String labelText, Node input) {
    Label label = new Label(labelText);
    label.getStyleClass().add("field-label");
    return new VBox(5, label, input);
  }

  private static void showError(Label label, String message) {
    label.setText(message);
    label.setVisible(true);
    label.setManaged(true);
  }

  private static void hideError(Label label) {
    label.setText("");
    label.setVisible(false);
    label.setManaged(false);
  }

  private static void setDisabled(boolean disabled, Node... nodes) {
    for (Node node : nodes) {
      node.setDisable(disabled);
    }
  }
}

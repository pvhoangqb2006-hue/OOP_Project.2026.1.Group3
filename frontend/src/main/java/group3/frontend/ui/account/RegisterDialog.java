package group3.frontend.ui.account;

import group3.frontend.api.AuthApi;
import group3.frontend.api.dto.AuthDtos.LoginResponse;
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

public final class RegisterDialog extends ScrollPane {
  private final AuthApi authApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final Runnable onAuthenticated;
  private final Runnable onOpenLogin;
  private final Runnable onCancel;

  private final TextField fullNameField = new TextField();
  private final TextField emailField = new TextField();
  private final TextField phoneField = new TextField();
  private final PasswordField passwordField = new PasswordField();
  private final PasswordField confirmField = new PasswordField();

  public RegisterDialog(
      AuthApi authApi,
      AppState state,
      ApiTaskRunner tasks,
      Runnable onAuthenticated,
      Runnable onOpenLogin,
      Runnable onCancel) {
    this.authApi = Objects.requireNonNull(authApi, "authApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.onAuthenticated = Objects.requireNonNull(onAuthenticated, "onAuthenticated");
    this.onOpenLogin = onOpenLogin;
    this.onCancel = Objects.requireNonNull(onCancel, "onCancel");

    VBox card = buildCard();
    VBox wrapper = new VBox(card);
    wrapper.setAlignment(Pos.TOP_CENTER);
    wrapper.setPadding(new Insets(30, 24, 50, 24));

    setContent(wrapper);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");
  }

  public void focusInitialField() {
    Platform.runLater(fullNameField::requestFocus);
  }

  private VBox buildCard() {
    Label heading = new Label("Create your account");
    heading.getStyleClass().add("section-title");
    Label subtitle = new Label("Your guest cart and favorites will automatically merge once you join.");
    subtitle.getStyleClass().add("muted");
    subtitle.setWrapText(true);

    fullNameField.setPromptText("Nguyen Van A");
    emailField.setPromptText("you@example.com");
    phoneField.setPromptText("0901000003");
    passwordField.setPromptText("At least 6 characters");
    confirmField.setPromptText("Re-enter password");

    Label errorLabel = new Label();
    errorLabel.getStyleClass().add("inline-error");
    errorLabel.setWrapText(true);
    errorLabel.setVisible(false);
    errorLabel.setManaged(false);

    Button submitButton = new Button("Create account");
    submitButton.getStyleClass().add("primary-button");

    Button cancelButton = new Button("Back to shop");
    cancelButton.getStyleClass().add("quiet-button");
    cancelButton.setOnAction(event -> onCancel.run());

    Runnable submit = () -> {
      String fullName = fullNameField.getText() == null ? "" : fullNameField.getText().trim();
      String email = emailField.getText() == null ? "" : emailField.getText().trim();
      String phone = phoneField.getText() == null ? "" : phoneField.getText().trim();
      String password = passwordField.getText() == null ? "" : passwordField.getText();
      String confirm = confirmField.getText() == null ? "" : confirmField.getText();

      String validationError = validate(fullName, email, phone, password, confirm);
      if (validationError != null) {
        showError(errorLabel, validationError);
        return;
      }

      hideError(errorLabel);
      setDisabled(
          true,
          fullNameField,
          emailField,
          phoneField,
          passwordField,
          confirmField,
          submitButton,
          cancelButton);
      submitButton.setText("Creating…");

      tasks.run(
          "Creating your account…",
          () -> {
            authApi.register(email, password, fullName, phone);
            LoginResponse login = authApi.login(email, password);
            return login;
          },
          login -> {
            state.applyLogin(login.user());
            state.setStatus("Account created. Welcome, " + state.displayIdentity() + "!");
            onAuthenticated.run();
          },
          exception -> {
            setDisabled(
                false,
                fullNameField,
                emailField,
                phoneField,
                passwordField,
                confirmField,
                submitButton,
                cancelButton);
            submitButton.setText("Create account");
            showError(errorLabel, tasks.describeError(exception));
          });
    };

    submitButton.setOnAction(event -> submit.run());
    fullNameField.setOnAction(event -> emailField.requestFocus());
    emailField.setOnAction(event -> phoneField.requestFocus());
    phoneField.setOnAction(event -> passwordField.requestFocus());
    passwordField.setOnAction(event -> confirmField.requestFocus());
    confirmField.setOnAction(event -> submit.run());

    HBox actions = new HBox(10, UiHelpers.spacer(), cancelButton, submitButton);
    actions.setAlignment(Pos.CENTER_RIGHT);

    VBox card = new VBox(
        11,
        heading,
        subtitle,
        fieldGroup("Full name", fullNameField),
        fieldGroup("Email", emailField),
        fieldGroup("Phone number", phoneField),
        fieldGroup("Password", passwordField),
        fieldGroup("Confirm password", confirmField),
        errorLabel,
        actions);

    if (onOpenLogin != null) {
      Button switchButton = new Button("Already have an account? Sign in");
      switchButton.getStyleClass().add("link-button");
      switchButton.setOnAction(event -> onOpenLogin.run());
      card.getChildren().add(new HBox(switchButton));
    }

    card.getStyleClass().add("dialog-card");
    card.setPadding(new Insets(26, 28, 24, 28));
    card.setMaxWidth(460);
    return card;
  }

  private static String validate(
      String fullName, String email, String phone, String password, String confirm) {
    if (fullName.isBlank()) {
      return "Full name is required.";
    }
    String emailError = UiHelpers.validateEmail(email);
    if (emailError != null) {
      return emailError;
    }
    String phoneError = UiHelpers.validatePhone(phone);
    if (phoneError != null) {
      return phoneError;
    }
    String passwordError = UiHelpers.validatePassword(password);
    if (passwordError != null) {
      return passwordError;
    }
    if (!password.equals(confirm)) {
      return "Passwords do not match.";
    }
    return null;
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

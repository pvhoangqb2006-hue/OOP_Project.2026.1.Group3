package group3.frontend.ui.account;

import group3.frontend.api.ApiException;
import group3.frontend.api.AuthApi;
import group3.frontend.api.dto.AuthDtos.User;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.ui.components.UiHelpers;
import java.util.Objects;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public final class ProfileView extends ScrollPane {
  private final AuthApi authApi;
  private final AppState state;
  private final ApiTaskRunner tasks;
  private final Runnable onSignOut;

  private final Label displayNameLabel = new Label();
  private final Label emailLabel = new Label();
  private final Label roleBadge = new Label();
  private final Label statusBadge = new Label();

  private final TextField fullNameField = new TextField();
  private final TextField phoneField = new TextField();
  private final Label profileFeedback = new Label();
  private final Button saveProfileButton = new Button("Save changes");

  private final PasswordField currentPasswordField = new PasswordField();
  private final PasswordField newPasswordField = new PasswordField();
  private final PasswordField confirmPasswordField = new PasswordField();
  private final Label passwordFeedback = new Label();
  private final Button changePasswordButton = new Button("Update password");

  public ProfileView(
      AuthApi authApi, AppState state, ApiTaskRunner tasks, Runnable onSignOut) {
    this.authApi = Objects.requireNonNull(authApi, "authApi");
    this.state = Objects.requireNonNull(state, "state");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.onSignOut = Objects.requireNonNull(onSignOut, "onSignOut");

    VBox content = new VBox(22, buildOverviewCard(), buildProfileFormCard(), buildPasswordCard());
    content.setPadding(new Insets(28, 38, 50, 38));
    content.setMaxWidth(760);

    VBox wrapper = new VBox(content);
    wrapper.setAlignment(Pos.TOP_CENTER);
    setContent(wrapper);
    setFitToWidth(true);
    getStyleClass().add("store-scroll");

    state.currentUserProperty().addListener((obs, oldUser, newUser) -> populate(newUser));
    populate(state.currentUser());
  }

  public void refreshFromServer() {
    if (!state.isAuthenticated()) {
      return;
    }
    tasks.run(
        "Refreshing profile…",
        authApi::getMyProfile,
        user -> {
          state.applyUpdatedUser(user);
          populate(user);
          state.setStatus("Profile is up to date.");
        });
  }

  private VBox buildOverviewCard() {
    displayNameLabel.getStyleClass().add("hero-title");
    emailLabel.getStyleClass().add("muted");
    roleBadge.getStyleClass().add("role-badge");
    statusBadge.getStyleClass().add("status-badge");

    HBox badges = new HBox(8, roleBadge, statusBadge);
    badges.setAlignment(Pos.CENTER_LEFT);

    Button refreshButton = new Button("Refresh");
    refreshButton.getStyleClass().add("quiet-button");
    refreshButton.disableProperty().bind(state.busyProperty());
    refreshButton.setOnAction(event -> refreshFromServer());

    Button signOutButton = new Button("Sign out");
    signOutButton.getStyleClass().add("danger-button");
    signOutButton.disableProperty().bind(state.busyProperty());
    signOutButton.setOnAction(event -> onSignOut.run());

    HBox topRow = new HBox(12, new VBox(4, displayNameLabel, emailLabel, badges), UiHelpers.spacer(), refreshButton,
        signOutButton);
    topRow.setAlignment(Pos.CENTER_LEFT);

    VBox card = new VBox(12, topRow);
    card.getStyleClass().add("card");
    return card;
  }

  private VBox buildProfileFormCard() {
    Label title = new Label("Personal information");
    title.getStyleClass().add("section-title");
    Label hint = new Label("Keep your contact details up to date for deliveries.");
    hint.getStyleClass().add("muted");

    fullNameField.setPromptText("Full name");
    phoneField.setPromptText("0901000003");
    configureFeedback(profileFeedback);

    saveProfileButton.getStyleClass().add("primary-button");
    saveProfileButton.disableProperty().bind(state.busyProperty());
    saveProfileButton.setOnAction(event -> submitProfileUpdate());

    VBox card = new VBox(
        12,
        title,
        hint,
        fieldGroup("Full name", fullNameField),
        fieldGroup("Phone number", phoneField),
        profileFeedback,
        new HBox(saveProfileButton));
    card.getStyleClass().add("card");
    return card;
  }

  private VBox buildPasswordCard() {
    Label title = new Label("Security & password");
    title.getStyleClass().add("section-title");
    Label hint = new Label("Changing your password rotates your session ID automatically for security.");
    hint.getStyleClass().add("muted");

    currentPasswordField.setPromptText("Current password");
    newPasswordField.setPromptText("At least 6 characters");
    confirmPasswordField.setPromptText("Re-enter new password");
    configureFeedback(passwordFeedback);

    changePasswordButton.getStyleClass().add("primary-button");
    changePasswordButton.disableProperty().bind(state.busyProperty());
    changePasswordButton.setOnAction(event -> submitPasswordChange());

    VBox card = new VBox(
        12,
        title,
        hint,
        fieldGroup("Current password", currentPasswordField),
        fieldGroup("New password", newPasswordField),
        fieldGroup("Confirm new password", confirmPasswordField),
        passwordFeedback,
        new HBox(changePasswordButton));
    card.getStyleClass().add("card");
    return card;
  }

  private void populate(User user) {
    if (user == null) {
      displayNameLabel.setText("Guest");
      emailLabel.setText("");
      roleBadge.setText("Guest");
      statusBadge.setText("");
      fullNameField.clear();
      phoneField.clear();
      return;
    }
    displayNameLabel.setText(UiHelpers.nonBlank(user.fullName(), user.email()));
    emailLabel.setText(UiHelpers.nonBlank(user.email(), ""));
    roleBadge.setText(user.displayRole());
    statusBadge.setText(UiHelpers.nonBlank(user.status(), "ACTIVE"));
    fullNameField.setText(user.fullName() == null ? "" : user.fullName());
    phoneField.setText(user.phone() == null ? "" : user.phone());
  }

  private void submitProfileUpdate() {
    String fullName = fullNameField.getText() == null ? "" : fullNameField.getText().trim();
    String phone = phoneField.getText() == null ? "" : phoneField.getText().trim();
    if (fullName.isBlank()) {
      showFeedback(profileFeedback, "Full name is required.", true);
      return;
    }
    String phoneError = UiHelpers.validatePhone(phone);
    if (phoneError != null) {
      showFeedback(profileFeedback, phoneError, true);
      return;
    }

    hideFeedback(profileFeedback);
    tasks.run(
        "Saving profile…",
        () -> authApi.updateMyProfile(fullName, phone),
        updated -> {
          state.applyUpdatedUser(updated);
          state.setStatus("Profile saved.");
          showFeedback(profileFeedback, "Profile details updated.", false);
        },
        exception -> showFeedback(profileFeedback, tasks.describeError(exception), true));
  }

  private void submitPasswordChange() {
    String oldPassword = currentPasswordField.getText() == null ? "" : currentPasswordField.getText();
    String newPassword = newPasswordField.getText() == null ? "" : newPasswordField.getText();
    String confirm = confirmPasswordField.getText() == null ? "" : confirmPasswordField.getText();

    if (oldPassword.isEmpty()) {
      showFeedback(passwordFeedback, "Current password is required.", true);
      return;
    }
    String newPasswordError = UiHelpers.validatePassword(newPassword);
    if (newPasswordError != null) {
      showFeedback(passwordFeedback, newPasswordError, true);
      return;
    }
    if (!newPassword.equals(confirm)) {
      showFeedback(passwordFeedback, "New passwords do not match.", true);
      return;
    }

    hideFeedback(passwordFeedback);
    tasks.run(
        "Updating password…",
        () -> {
          authApi.changePassword(oldPassword, newPassword);
          return Boolean.TRUE;
        },
        ignored -> {
          currentPasswordField.clear();
          newPasswordField.clear();
          confirmPasswordField.clear();
          state.setStatus("Password updated.");
          showFeedback(passwordFeedback, "Password changed successfully.", false);
        },
        exception -> {
          String message = exception instanceof ApiException apiEx && "INVALID_CREDENTIALS".equals(apiEx.code())
              ? "Current password is incorrect."
              : tasks.describeError(exception);
          showFeedback(passwordFeedback, message, true);
        });
  }

  private static VBox fieldGroup(String labelText, javafx.scene.Node input) {
    Label label = new Label(labelText);
    label.getStyleClass().add("field-label");
    return new VBox(5, label, input);
  }

  private static void configureFeedback(Label label) {
    label.setWrapText(true);
    label.setVisible(false);
    label.setManaged(false);
  }

  private static void showFeedback(Label label, String message, boolean error) {
    label.getStyleClass().removeAll("inline-error", "inline-success");
    label.getStyleClass().add(error ? "inline-error" : "inline-success");
    label.setText(message);
    label.setVisible(true);
    label.setManaged(true);
  }

  private static void hideFeedback(Label label) {
    label.setText("");
    label.setVisible(false);
    label.setManaged(false);
  }
}

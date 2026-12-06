package group3.frontend;

import group3.frontend.api.ApiClient;
import group3.frontend.api.AuthApi;
import group3.frontend.api.CatalogApi;
import group3.frontend.api.CommerceApi;
import group3.frontend.api.EngagementApi;
import group3.frontend.state.ApiTaskRunner;
import group3.frontend.state.AppState;
import group3.frontend.tracking.EventTracker;
import group3.frontend.ui.MainShell;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class FashionStoreClientApp extends Application {
  private static final String DEFAULT_API_URL = "http://localhost:8080";

  private ApiTaskRunner tasks;
  private EventTracker tracker;
  private MainShell shell;

  @Override
  public void start(Stage stage) {
    URI baseUri = apiBaseUri();
    ApiClient apiClient = new ApiClient(baseUri);
    AuthApi authApi = new AuthApi(apiClient);
    CatalogApi catalogApi = new CatalogApi(apiClient);
    CommerceApi commerceApi = new CommerceApi(apiClient);
    EngagementApi engagementApi = new EngagementApi(apiClient);

    AppState state = new AppState();
    tasks = new ApiTaskRunner(baseUri, state);
    tracker = new EventTracker(engagementApi);

    shell = new MainShell(authApi, catalogApi, commerceApi, engagementApi, state, tasks, tracker);
    Scene scene = new Scene(shell, 1180, 820);
    scene.getStylesheets().add(getClass().getResource("/styles.css").toExternalForm());

    stage.setTitle("Fashion Store");
    stage.setMinWidth(780);
    stage.setMinHeight(620);
    stage.setScene(scene);
    stage.show();

    shell.bootstrap();
  }

  @Override
  public void stop() {
    if (shell != null) {
      shell.onWindowClose();
    }
    if (tracker != null) {
      tracker.shutdown();
    }
    if (tasks != null) {
      tasks.shutdown();
    }
  }

  private static URI apiBaseUri() {
    String configured = System.getenv().getOrDefault("FASHION_API_BASE_URL", DEFAULT_API_URL);
    try {
      return new URI(configured);
    } catch (URISyntaxException exception) {
      throw new IllegalArgumentException("Invalid FASHION_API_BASE_URL", exception);
    }
  }

  public static void main(String[] args) {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    if (os.contains("mac")) {
      if (System.getProperty("prism.order") == null) {
        System.setProperty("prism.order", "mtl,es2,sw");
      }
      if (System.getProperty("prism.lcdtext") == null) {
        System.setProperty("prism.lcdtext", "false");
      }
    }
    launch(args);
  }
}

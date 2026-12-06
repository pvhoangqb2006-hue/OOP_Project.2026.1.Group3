package group3.frontend.state;

import group3.frontend.api.ApiException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.application.Platform;

public final class ApiTaskRunner {
  private final URI baseUri;
  private final AppState state;
  private final ExecutorService executor = Executors.newSingleThreadExecutor(
      runnable -> {
        Thread thread = new Thread(runnable, "fashion-store-api");
        thread.setDaemon(true);
        return thread;
      });

  public ApiTaskRunner(URI baseUri, AppState state) {
    this.baseUri = Objects.requireNonNull(baseUri, "baseUri");
    this.state = Objects.requireNonNull(state, "state");
  }

  public <T> void run(String busyMessage, ApiCall<T> call, Consumer<T> onSuccess) {
    run(busyMessage, call, onSuccess, null);
  }

  public <T> void run(
      String busyMessage,
      ApiCall<T> call,
      Consumer<T> onSuccess,
      Consumer<Exception> onError) {
    state.beginTask(busyMessage);
    executor.submit(
        () -> {
          try {
            T result = call.run();
            Platform.runLater(
                () -> {
                  state.endTask(null);
                  onSuccess.accept(result);
                });
          } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            deliverFailure(new IOException("Request was interrupted.", exception), onError, true);
          } catch (IOException | RuntimeException exception) {
            deliverFailure(exception, onError, true);
          }
        });
  }

  public <T> void runSilent(
      ApiCall<T> call, Consumer<T> onSuccess, Consumer<Exception> onError) {
    executor.submit(
        () -> {
          try {
            T result = call.run();
            Platform.runLater(() -> onSuccess.accept(result));
          } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            deliverFailure(new IOException("Request was interrupted.", exception), onError, false);
          } catch (IOException | RuntimeException exception) {
            deliverFailure(exception, onError, false);
          }
        });
  }

  public String describeError(Exception exception) {
    if (exception instanceof ApiException apiException) {
      return apiException.friendlyMessage();
    }
    if (exception instanceof HttpTimeoutException) {
      return "The backend request timed out. Check that the backend is running, then retry.";
    }
    return "Could not reach the backend at " + baseUri + ". Check that it is running.";
  }

  public void shutdown() {
    executor.shutdownNow();
  }

  private void deliverFailure(
      Exception exception, Consumer<Exception> onError, boolean trackedBusy) {
    Platform.runLater(
        () -> {
          String message = describeError(exception);
          if (trackedBusy) {
            state.endTask(message);
          }
          if (onError != null) {
            onError.accept(exception);
          } else {
            state.setError(message);
          }
        });
  }

  @FunctionalInterface
  public interface ApiCall<T> {
    T run() throws IOException, InterruptedException;
  }
}

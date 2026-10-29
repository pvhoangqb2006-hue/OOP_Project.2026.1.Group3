package group3.application.port.persistence;

import java.util.function.Supplier;

public interface UnitOfWork {
  <T extends java.io.Serializable> T snapshot(T value);

  long catalogRevision();

  <T> T read(Supplier<T> action);

  <T> T write(Supplier<T> action);

  default void run(Runnable action) {
    write(
        () -> {
          action.run();
          return null;
        });
  }
}

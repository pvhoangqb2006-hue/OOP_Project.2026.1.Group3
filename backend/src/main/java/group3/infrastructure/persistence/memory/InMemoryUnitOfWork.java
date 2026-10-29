package group3.infrastructure.persistence.memory;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.common.BaseEntity;
import java.io.*;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/** Demo adapter: commits a detached object graph atomically, discards failed writes. */
public final class InMemoryUnitOfWork implements UnitOfWork {
  static final class State implements Serializable {
    final Map<String, LinkedHashMap<String, BaseEntity>> tables = new HashMap<>();
    long catalogRevision;
  }

  private record Scope(State state, boolean writable) {}

  private final ReentrantLock lock = new ReentrantLock(true);
  private final ThreadLocal<Scope> scope = new ThreadLocal<>();
  private State committed = new State();

  public <T> T read(Supplier<T> action) {
    return execute(false, action);
  }

  public <T> T write(Supplier<T> action) {
    return execute(true, action);
  }

  private <T> T execute(boolean writable, Supplier<T> action) {
    Scope nested = scope.get();
    if (nested != null) {
      if (writable && !nested.writable())
        throw new IllegalStateException("Write inside read-only transaction");
      return action.get();
    }
    lock.lock();
    try {
      State working = snapshot(committed);
      scope.set(new Scope(working, writable));
      T result = action.get();
      if (writable
          && (!sameTable(committed, working, "products")
              || !sameTable(committed, working, "categories"))) working.catalogRevision++;
      // Copy again so returned domain objects cannot mutate committed state.
      if (writable) committed = snapshot(working);
      return result;
    } finally {
      scope.remove();
      lock.unlock();
    }
  }

  private boolean sameTable(State before, State after, String table) {
    return java.util.Arrays.equals(bytes(before.tables.get(table)), bytes(after.tables.get(table)));
  }

  private byte[] bytes(Object value) {
    try {
      var bytes = new ByteArrayOutputStream();
      try (var out = new ObjectOutputStream(bytes)) {
        out.writeObject(value);
      }
      return bytes.toByteArray();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  public long catalogRevision() {
    if (scope.get() == null) throw new IllegalStateException("Snapshot required");
    return scope.get().state().catalogRevision;
  }

  Map<String, BaseEntity> table(String name, boolean write) {
    Scope current = scope.get();
    if (current == null || write && !current.writable())
      throw new IllegalStateException("Repository requires a unit of work");
    return current.state().tables.computeIfAbsent(name, ignored -> new LinkedHashMap<>());
  }

  @SuppressWarnings("unchecked")
  public <T extends Serializable> T snapshot(T value) {
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
        out.writeObject(value);
      }
      // Only bytes serialized by this adapter are read; never deserialize external input.
      try (ObjectInputStream in =
          new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
        return (T) in.readObject();
      }
    } catch (IOException | ClassNotFoundException e) {
      throw new IllegalStateException("Cannot snapshot demo state", e);
    }
  }
}

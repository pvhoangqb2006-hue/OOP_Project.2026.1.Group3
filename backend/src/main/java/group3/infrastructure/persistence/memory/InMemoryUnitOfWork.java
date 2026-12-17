package group3.infrastructure.persistence.memory;

import group3.infrastructure.persistence.snapshot.SnapshotUnitOfWork;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

public final class InMemoryUnitOfWork extends SnapshotUnitOfWork {
  private final ReentrantLock lock = new ReentrantLock(true);
  private byte[] committed;

  @Override
  protected <T> T transact(boolean writable, Function<Transaction, T> action) {
    lock.lock();
    try {
      return action.apply(new Transaction() {
        public byte[] load() { return committed; }
        public void store(byte[] payload) { committed = payload; }
      });
    } finally {
      lock.unlock();
    }
  }
}

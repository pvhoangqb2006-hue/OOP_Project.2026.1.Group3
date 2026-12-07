package group3.infrastructure.persistence.memory;

import group3.domain.common.BaseEntity;
import group3.infrastructure.persistence.snapshot.SnapshotRepository;

public final class InMemoryRepository<T extends BaseEntity> extends SnapshotRepository<T> {
  public InMemoryRepository(InMemoryUnitOfWork transactions, String name) {
    super(transactions, name);
  }
}

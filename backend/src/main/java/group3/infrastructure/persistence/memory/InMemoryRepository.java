package group3.infrastructure.persistence.memory;

import group3.application.port.persistence.Repository;
import group3.domain.common.BaseEntity;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.validation.Guard;
import java.util.*;

public final class InMemoryRepository<T extends BaseEntity> implements Repository<T> {
  private final InMemoryUnitOfWork transactions;
  private final String name;

  public InMemoryRepository(InMemoryUnitOfWork transactions, String name) {
    this.transactions = transactions;
    this.name = name;
  }

  public void insert(T item) {
    Guard.notNull(item, "Entity");
    if (transactions.table(name, true).putIfAbsent(item.getId(), item) != null)
      throw new ConflictException("DUPLICATE_ID");
  }

  public void save(T item) {
    Guard.notNull(item, "Entity");
    if (!transactions.table(name, true).containsKey(item.getId()))
      throw new NotFoundException("RESOURCE_NOT_FOUND");
    transactions.table(name, true).put(item.getId(), item);
  }

  @SuppressWarnings("unchecked")
  public Optional<T> findById(String id) {
    return Optional.ofNullable((T) transactions.table(name, false).get(id));
  }

  @SuppressWarnings("unchecked")
  public List<T> findAll() {
    return transactions.table(name, false).values().stream().map(value -> (T) value).toList();
  }

  public void delete(T item) {
    transactions.table(name, true).remove(item.getId());
  }
}

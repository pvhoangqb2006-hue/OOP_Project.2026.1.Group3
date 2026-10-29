package group3.application.port.persistence;

import group3.domain.common.BaseEntity;
import group3.shared.exception.NotFoundException;
import java.util.*;

/** Operates on the current unit-of-work snapshot. Insert and update are distinct. */
public interface Repository<T extends BaseEntity> {
  void insert(T item);

  void save(T item);

  Optional<T> findById(String id);

  List<T> findAll();

  void delete(T item);

  default T getById(String id) {
    return findById(id).orElseThrow(() -> new NotFoundException("RESOURCE_NOT_FOUND"));
  }
}

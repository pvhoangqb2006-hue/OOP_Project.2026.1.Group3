package group3.domain.common;

import group3.shared.validation.Guard;
import java.io.Serializable;
import java.util.UUID;

public abstract class BaseEntity implements Serializable {
  private final String id;

  protected BaseEntity() {
    this(UUID.randomUUID().toString());
  }

  protected BaseEntity(String id) {
    this.id = Guard.notBlank(id, "ID");
  }

  public final String getId() {
    return id;
  }

  @Override
  public final boolean equals(Object other) {
    return this == other
        || other != null && getClass() == other.getClass() && id.equals(((BaseEntity) other).id);
  }

  @Override
  public final int hashCode() {
    return id.hashCode();
  }
}

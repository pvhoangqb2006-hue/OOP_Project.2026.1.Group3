package group3.domain.idempotency;

import group3.domain.common.BaseEntity;
import java.io.Serializable;
import java.time.Instant;

public final class OperationReceipt extends BaseEntity {
  private final String fingerprint;
  private final Serializable result;
  private final Instant expiresAt;

  public OperationReceipt(String id, String fingerprint, Serializable result, Instant expiresAt) {
    super(id);
    this.fingerprint = fingerprint;
    this.result = result;
    this.expiresAt = expiresAt;
  }

  public String fingerprint() {
    return fingerprint;
  }

  public Serializable result() {
    return result;
  }

  public Instant expiresAt() {
    return expiresAt;
  }
}

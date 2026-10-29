package group3.application.idempotency;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.idempotency.OperationReceipt;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import group3.shared.validation.Guard;
import java.io.Serializable;
import java.time.*;
import java.util.function.Supplier;

public final class IdempotencyService {
  public record Outcome<T>(T value, boolean replay) {}

  private final Repository<OperationReceipt> receipts;
  private final UnitOfWork transactions;
  private final Clock clock;

  public IdempotencyService(
      Repository<OperationReceipt> receipts, UnitOfWork transactions, Clock clock) {
    this.receipts = receipts;
    this.transactions = transactions;
    this.clock = clock;
  }

  public <T extends Serializable> T execute(
      String owner, String operation, String key, String fingerprint, Supplier<T> action) {
    return executeOutcome(owner, operation, key, fingerprint, action).value();
  }

  public <T extends Serializable> void complete(
      String owner, String operation, String key, T result) {
    String id = Fingerprint.of(owner, operation, key);
    OperationReceipt existing = receipts.getById(id);
    receipts.save(
        new OperationReceipt(
            id, existing.fingerprint(), transactions.snapshot(result), existing.expiresAt()));
  }

  @SuppressWarnings("unchecked")
  public <T extends Serializable> Outcome<T> executeOutcome(
      String owner, String operation, String key, String fingerprint, Supplier<T> action) {
    Guard.notBlank(key, "Idempotency-Key");
    if (key.length() > 128) throw new ValidationException("INVALID_IDEMPOTENCY_KEY");
    String id = Fingerprint.of(owner, operation, key);
    OperationReceipt existing = receipts.findById(id).orElse(null);
    if (existing != null) {
      if (!existing.fingerprint().equals(fingerprint))
        throw new ConflictException("IDEMPOTENCY_CONFLICT");
      if (!clock.instant().isBefore(existing.expiresAt()))
        throw new ConflictException("IDEMPOTENCY_EXPIRED");
      return new Outcome<>((T) existing.result(), true);
    }
    T result = action.get();
    receipts.insert(
        new OperationReceipt(
            id,
            fingerprint,
            transactions.snapshot(result),
            clock.instant().plus(Duration.ofHours(24))));
    return new Outcome<>(result, false);
  }
}

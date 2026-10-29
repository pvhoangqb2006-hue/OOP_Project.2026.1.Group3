package group3.infrastructure.payment;

import group3.application.port.payment.PaymentGateway;
import group3.domain.order.PaymentMethod;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.PaymentDeclinedException;
import group3.shared.money.Money;
import java.util.*;

/** Demo-only, idempotent adapter. No real financial operation is performed. */
public final class SimulatedPaymentGateway implements PaymentGateway {
  private boolean available = true;
  private final Map<String, String> charges = new HashMap<>();
  private final Map<String, String> fingerprints = new HashMap<>();
  private final Set<String> refunds = new HashSet<>();

  public synchronized void setAvailable(boolean available) {
    this.available = available;
  }

  public synchronized int chargeCount() {
    return charges.size();
  }

  public synchronized String charge(Money amount, PaymentMethod method, String key) {
    String fingerprint = Fingerprint.of(amount.toString(), method.name());
    checkKey(key, fingerprint);
    if (charges.containsKey(key)) return charges.get(key);
    if (!available) throw new PaymentDeclinedException("PAYMENT_DECLINED");
    String id = "DEMO-" + UUID.randomUUID();
    charges.put(key, id);
    fingerprints.put(key, fingerprint);
    return id;
  }

  public synchronized void refund(String transaction, Money amount, String key) {
    String fingerprint = Fingerprint.of(transaction, amount.toString());
    checkKey(key, fingerprint);
    if (refunds.contains(key)) return;
    if (!available) throw new PaymentDeclinedException("REFUND_DECLINED");
    if (!charges.containsValue(transaction)) throw new BusinessRuleException("UNKNOWN_TRANSACTION");
    refunds.add(key);
    fingerprints.put(key, fingerprint);
  }

  private void checkKey(String key, String fingerprint) {
    if (fingerprints.containsKey(key) && !fingerprints.get(key).equals(fingerprint))
      throw new ConflictException("IDEMPOTENCY_CONFLICT");
  }
}

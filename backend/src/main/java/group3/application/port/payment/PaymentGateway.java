package group3.application.port.payment;

import group3.domain.order.PaymentMethod;
import group3.shared.money.Money;

/**
 * Implementations MUST deduplicate charge/refund by key and distinguish definite declines from
 * unknown outcomes.
 */
public interface PaymentGateway {
  String charge(Money amount, PaymentMethod method, String idempotencyKey);

  void refund(String transactionId, Money amount, String idempotencyKey);
}

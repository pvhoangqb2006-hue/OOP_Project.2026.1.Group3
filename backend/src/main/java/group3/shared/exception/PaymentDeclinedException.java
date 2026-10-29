package group3.shared.exception;

/**
 * A definite failure with no financial effect; unknown provider outcomes must not use this type.
 */
public final class PaymentDeclinedException extends BusinessRuleException {
  public PaymentDeclinedException(String message) {
    super(message);
  }
}

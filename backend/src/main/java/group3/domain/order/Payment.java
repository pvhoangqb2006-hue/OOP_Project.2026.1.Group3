package group3.domain.order;

import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;

public final class Payment implements java.io.Serializable {
  private final PaymentMethod method;
  private final Money amount;
  private PaymentStatus status = PaymentStatus.UNPAID;
  private String transactionId;
  private int attempt;

  public int getAttempt() {
    return attempt;
  }

  Payment(PaymentMethod method, Money amount) {
    this.method = Guard.notNull(method, "Method");
    this.amount = amount;
  }

  public void begin() {
    if (status != PaymentStatus.UNPAID && status != PaymentStatus.FAILED)
      throw new ConflictException("PAYMENT_IN_PROGRESS");
    status = PaymentStatus.PROCESSING;
    attempt++;
  }

  public void markPaid(String id) {
    if (method.isOnline() && status != PaymentStatus.PROCESSING
        || !method.isOnline() && status != PaymentStatus.UNPAID)
      throw new ConflictException("INVALID_PAYMENT_STATE");
    transactionId = Guard.notBlank(id, "Transaction ID");
    status = PaymentStatus.PAID;
  }

  public void markFailed() {
    if (status != PaymentStatus.PROCESSING) throw new ConflictException("INVALID_PAYMENT_STATE");
    status = PaymentStatus.FAILED;
  }

  public void beginRefund() {
    if (status != PaymentStatus.PAID) throw new ConflictException("INVALID_PAYMENT_STATE");
    status = PaymentStatus.REFUNDING;
  }

  public void refundFailed() {
    if (status != PaymentStatus.REFUNDING) throw new ConflictException("INVALID_PAYMENT_STATE");
    status = PaymentStatus.PAID;
  }

  public void markRefunded() {
    if (status != PaymentStatus.REFUNDING) throw new ConflictException("INVALID_PAYMENT_STATE");
    status = PaymentStatus.REFUNDED;
  }

  public boolean isPaid() {
    return status == PaymentStatus.PAID;
  }

  public PaymentMethod getMethod() {
    return method;
  }

  public Money getAmount() {
    return amount;
  }

  public PaymentStatus getStatus() {
    return status;
  }

  public String getTransactionId() {
    return transactionId;
  }
}

package group3.infrastructure.payment;

import group3.application.port.payment.PaymentGateway;
import group3.domain.order.PaymentMethod;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.PaymentDeclinedException;
import group3.shared.money.Money;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cổng thanh toán mô phỏng, chống xử lý trùng theo khóa và cho phép giả lập mất khả dụng. Không thực hiện
 * giao dịch tài chính thật.
 */
public final class SimulatedPaymentGateway implements PaymentGateway {
  // Cờ giả lập nhà cung cấp có thể xử lý giao dịch.
  private boolean available = true;
  // Các giao dịch đã thu theo khóa chống trùng.
  private final Map<String, String> charges = new HashMap<>();
  // Nội dung đã băm ứng với mỗi khóa để ngăn dùng sai khóa.
  private final Map<String, String> fingerprints = new HashMap<>();
  // Các khóa hoàn tiền mô phỏng đã xử lý thành công.
  private final Set<String> refunds = new HashSet<>();

  /**
   * Bật/tắt khả năng xử lý để mô phỏng nhà cung cấp từ chối.
   */
  public synchronized void setAvailable(boolean available) {
    this.available = available;
  }

  /**
   * Đếm các lần thu tiền mô phỏng duy nhất đã ghi nhận.
   */
  public synchronized int chargeCount() {
    return charges.size();
  }

  /**
   * Kiểm tra nội dung theo khóa, trả giao dịch cũ nếu lặp; nếu khả dụng thì tạo mã DEMO và lưu.
   */  @Override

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

  /**
   * Chống hoàn trùng, kiểm tra khả dụng và giao dịch gốc trước khi ghi nhận hoàn mô phỏng.
   */  @Override

  public synchronized void refund(String transaction, Money amount, String key) {
    String fingerprint = Fingerprint.of(transaction, amount.toString());
    checkKey(key, fingerprint);
    if (refunds.contains(key)) return;
    if (!available) throw new PaymentDeclinedException("REFUND_DECLINED");
    if (!charges.containsValue(transaction)) throw new BusinessRuleException("UNKNOWN_TRANSACTION");
    refunds.add(key);
    fingerprints.put(key, fingerprint);
  }

  /**
   * Ngăn dùng lại cùng khóa với số tiền, phương thức hoặc giao dịch khác.
   */
  private void checkKey(String key, String fingerprint) {
    if (fingerprints.containsKey(key) && !fingerprints.get(key).equals(fingerprint))
      throw new ConflictException("IDEMPOTENCY_CONFLICT");
  }
}

package group3.application.idempotency;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.domain.idempotency.OperationReceipt;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import group3.shared.validation.Guard;
import java.io.Serializable;
import java.time.Clock;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * Chống thực thi lặp theo người dùng, loại thao tác và khóa yêu cầu. So khớp dấu vân tay nội dung và lưu bản
 * chụp kết quả trong 24 giờ.
 */
public final class IdempotencyService {
  /**
   * Kết quả thao tác cùng cờ replay cho biết đang phát lại kết quả đã lưu.
   *
   * @param value Giá trị kết quả thao tác.
   * @param replay True nếu kết quả được lấy từ lần xử lý trước.
   */
  public record Outcome<T>(T value, boolean replay) {}

  // Repository lưu kết quả chống xử lý trùng.
  private final Repository<OperationReceipt> receipts;
  // Bộ điều phối giao dịch và tạo bản chụp dữ liệu.
  private final UnitOfWork transactions;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public IdempotencyService(
      Repository<OperationReceipt> receipts, UnitOfWork transactions, Clock clock) {
    this.receipts = receipts;
    this.transactions = transactions;
    this.clock = clock;
  }

  /**
   * Thực hiện hoặc phát lại thao tác và trả riêng giá trị kết quả.
   */
  public <T extends Serializable> T execute(
      String owner, String operation, String key, String fingerprint, Supplier<T> action) {
    return executeOutcome(owner, operation, key, fingerprint, action).value();
  }

  /**
   * Thay bản chụp kết quả đã lưu sau khi thao tác bên ngoài hoàn tất, giữ nguyên dấu vân tay và hạn.
   */
  public <T extends Serializable> void complete(String id, T result) {
    OperationReceipt existing = receipts.getById(id);
    receipts.save(
        new OperationReceipt(
            id, existing.fingerprint(), transactions.snapshot(result), existing.expiresAt()));
  }

  public String receiptId(String owner, String operation, String key) {
    return Fingerprint.of(owner, operation, key);
  }

  /**
   * Kiểm tra khóa, nội dung và hạn; phát lại kết quả cũ hoặc chạy thao tác và lưu kết quả trong 24 giờ.
   */
  @SuppressWarnings("unchecked")
  public <T extends Serializable> Outcome<T> executeOutcome(
      String owner, String operation, String key, String fingerprint, Supplier<T> action) {
    Guard.notBlank(key, "Idempotency-Key");
    if (key.length() > 128) throw new ValidationException("INVALID_IDEMPOTENCY_KEY");
    String id = receiptId(owner, operation, key);
    OperationReceipt existing = receipts.findById(id).orElse(null);
    // Cùng khóa chỉ được phát lại khi nội dung giống hệt và kết quả chưa hết hạn.
    if (existing != null) {
      if (!existing.fingerprint().equals(fingerprint))
        throw new ConflictException("IDEMPOTENCY_CONFLICT");
      if (!clock.instant().isBefore(existing.expiresAt()))
        throw new ConflictException("IDEMPOTENCY_EXPIRED");
      return new Outcome<>((T) existing.result(), true);
    }
    // Chỉ chạy tác vụ khi chưa có biên nhận; bản chụp giúp giữ nguyên kết quả lần đầu.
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

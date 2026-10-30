package group3.domain.idempotency;

import group3.domain.common.BaseEntity;
import java.io.Serializable;
import java.time.Instant;

/**
 * Lưu dấu vân tay nội dung, bản chụp kết quả và hạn sử dụng của một thao tác để trả lại kết quả khi nhận yêu
 * cầu trùng.
 */
public final class OperationReceipt extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Dấu vân tay của nội dung yêu cầu.
  private final String fingerprint;
  // Bản chụp kết quả đã thực hiện.
  private final Serializable result;
  // Thời điểm hết hiệu lực.
  private final Instant expiresAt;

  /**
   * Lưu khóa định danh, dấu vân tay, bản chụp kết quả và thời hạn chống xử lý trùng.
   */
  public OperationReceipt(String id, String fingerprint, Serializable result, Instant expiresAt) {
    super(id);
    this.fingerprint = fingerprint;
    this.result = result;
    this.expiresAt = expiresAt;
  }

  /**
   * Trả dấu vân tay nội dung để phát hiện dùng lại khóa với yêu cầu khác.
   */
  public String fingerprint() {
    return fingerprint;
  }

  /**
   * Trả bản chụp kết quả thao tác đã lưu.
   */
  public Serializable result() {
    return result;
  }

  /**
   * Trả thời điểm hết hạn của kết quả chống xử lý trùng.
   */
  public Instant expiresAt() {
    return expiresAt;
  }
}

package group3.application.port.payment;

/**
 * Kết quả tra cứu một giao dịch theo khóa chống trùng, dùng khi đối soát các lần thu/hoàn tiền chưa rõ kết quả.
 *
 * @param outcome Trạng thái nhà cung cấp ghi nhận cho khóa.
 * @param transactionId Mã giao dịch khi thành công, null trong các trường hợp khác.
 */
public record PaymentLookup(Outcome outcome, String transactionId) {
  /**
   * Các trạng thái tra cứu: thành công, bị từ chối, không có giao dịch hoặc chưa xác định.
   */
  public enum Outcome {
    SUCCEEDED,
    DECLINED,
    NOT_FOUND,
    UNKNOWN
  }

  /**
   * Tạo kết quả thành công kèm mã giao dịch.
   */
  public static PaymentLookup succeeded(String transactionId) {
    return new PaymentLookup(Outcome.SUCCEEDED, transactionId);
  }

  /**
   * Tạo kết quả không mang mã giao dịch.
   */
  public static PaymentLookup of(Outcome outcome) {
    return new PaymentLookup(outcome, null);
  }
}

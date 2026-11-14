package group3.application.port.recommendation;

/**
 * Báo thành phần gợi ý không dùng được cho lượt hiện tại kèm mã lý do như TIMEOUT, UNAVAILABLE,
 * INVALID_RESPONSE hoặc INCOMPATIBLE_VERSION; dịch vụ gợi ý bắt lỗi này để dùng phương án dự phòng.
 */
public class RecommendationException extends RuntimeException {
  // Phiên bản tuần tự hóa của lớp ngoại lệ.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Mã lý do không dùng được thành phần gợi ý.
  private final String reason;

  /**
   * Tạo ngoại lệ với mã lý do.
   */
  public RecommendationException(String reason) {
    super(reason);
    this.reason = reason;
  }

  /**
   * Tạo ngoại lệ với mã lý do và nguyên nhân gốc.
   */
  public RecommendationException(String reason, Throwable cause) {
    super(reason, cause);
    this.reason = reason;
  }

  /**
   * Trả mã lý do.
   */
  public String getReason() {
    return reason;
  }
}

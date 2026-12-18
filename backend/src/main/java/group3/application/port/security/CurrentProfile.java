package group3.application.port.security;

import java.time.Instant;

/**
 * Cung cấp ID hồ sơ ẩn danh gắn với phiên hiện tại; giá trị do backend lưu trong phiên, không lấy từ dữ liệu
 * client tự khai báo.
 */
public interface CurrentProfile {
  /**
   * Trả ID hồ sơ ẩn danh của phiên hoặc null nếu phiên chưa có hồ sơ.
   */
  String profileId();

  /** Trả thời điểm bắt đầu phiên hiện tại nếu có. */
  default Instant sessionStartedAt() {
    return null;
  }
}

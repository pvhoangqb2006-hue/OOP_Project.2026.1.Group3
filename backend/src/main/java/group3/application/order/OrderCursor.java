package group3.application.order;

import group3.domain.order.Order;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;

/**
 * Mã hóa và giải mã con trỏ phân trang đơn hàng. Con trỏ Base64 chứa dấu vân tay bộ lọc, thời điểm tạo và ID
 * của đơn cuối trang trước.
 */
final class OrderCursor {
  // Độ dài tối đa chấp nhận của con trỏ.
  private static final int MAX_LENGTH = 512;

  /**
   * Vị trí của đơn cuối trang trước theo thứ tự mới nhất trước.
   *
   * @param createdAt Thời điểm tạo đơn.
   * @param orderId ID đơn.
   */
  record Position(Instant createdAt, String orderId) {
    /**
     * Kiểm tra đơn đứng sau vị trí này trong thứ tự mới nhất trước, ID tăng dần khi trùng thời điểm.
     */
    boolean precedes(Order order) {
      int byTime = order.getCreatedAt().compareTo(createdAt);
      return byTime < 0 || byTime == 0 && order.getId().compareTo(orderId) > 0;
    }
  }

  /**
   * Ẩn constructor vì lớp chỉ cung cấp các hàm tiện ích static.
   */
  private OrderCursor() {}

  /**
   * Tạo con trỏ từ bộ lọc và đơn cuối của trang hiện tại.
   */
  static String encode(String filter, Order last) {
    String raw = filter + "|" + last.getCreatedAt() + "|" + last.getId();
    return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Giải mã con trỏ; báo INVALID_CURSOR khi sai định dạng và CURSOR_EXPIRED khi bộ lọc đã đổi.
   */
  static Position decode(String cursor, String filter) {
    String[] parts;
    try {
      if (cursor.length() > MAX_LENGTH) throw new IllegalArgumentException();
      parts =
          new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("[|]", -1);
      if (parts.length != 3 || parts[2].isBlank()) throw new IllegalArgumentException();
    } catch (IllegalArgumentException e) {
      throw new ValidationException("INVALID_CURSOR");
    }
    if (!parts[0].equals(filter)) throw new ConflictException("CURSOR_EXPIRED");
    try {
      return new Position(Instant.parse(parts[1]), parts[2]);
    } catch (DateTimeParseException e) {
      throw new ValidationException("INVALID_CURSOR");
    }
  }
}

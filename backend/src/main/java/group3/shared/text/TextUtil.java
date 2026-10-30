package group3.shared.text;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Tiện ích chuẩn hóa và tìm kiếm văn bản tiếng Việt không phân biệt hoa/thường, dấu và khoảng trắng thừa.
 */
public final class TextUtil {

  /**
   * Ẩn constructor vì lớp chỉ cung cấp các hàm tiện ích static.
   */
  private TextUtil() {}

  /**
   * Chuyển chữ thường, đổi đ thành d, bỏ dấu Unicode và gom khoảng trắng; null thành chuỗi rỗng.
   */
  public static String normalize(String text) {
    if (text == null) {
      return "";
    }
    String lower = text.toLowerCase(Locale.ROOT).replace('đ', 'd');
    String withoutAccents =
        Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    return withoutAccents.trim().replaceAll("\\s+", " ");
  }

  /**
   * Chuẩn hóa cả văn bản và từ khóa trước khi kiểm tra chứa chuỗi.
   */
  public static boolean containsIgnoreAccents(String text, String keyword) {
    return normalize(text).contains(normalize(keyword));
  }
}

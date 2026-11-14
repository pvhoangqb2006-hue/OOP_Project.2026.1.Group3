package group3.shared.json;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bộ đọc/ghi JSON tối giản cho dữ liệu trao đổi với dịch vụ bên ngoài. Bộ đọc theo đúng cú pháp JSON, giới hạn
 * độ sâu lồng nhau và báo IllegalArgumentException khi dữ liệu sai; object thành Map, mảng thành List, số
 * thành BigDecimal.
 */
public final class Json {
  // Độ sâu lồng nhau tối đa để chặn dữ liệu được dựng nhằm làm tràn ngăn xếp.
  private static final int MAX_DEPTH = 32;

  // Nội dung đang đọc.
  private final String text;
  // Vị trí ký tự hiện tại.
  private int position;

  /**
   * Chỉ dùng nội bộ cho một lần đọc.
   */
  private Json(String text) {
    this.text = text;
  }

  /**
   * Đọc toàn bộ chuỗi JSON thành Map, List, String, BigDecimal, Boolean hoặc null.
   */
  public static Object parse(String text) {
    if (text == null) throw new IllegalArgumentException("JSON is null");
    Json reader = new Json(text);
    reader.skipWhitespace();
    Object value = reader.value(0);
    reader.skipWhitespace();
    if (reader.position != text.length()) throw reader.error("Unexpected trailing data");
    return value;
  }

  /**
   * Ghi Map, Collection, String, Number, Boolean hoặc null thành chuỗi JSON.
   */
  public static String write(Object value) {
    StringBuilder out = new StringBuilder();
    append(out, value);
    return out.toString();
  }

  /**
   * Đọc một giá trị JSON tại vị trí hiện tại.
   */
  private Object value(int depth) {
    if (depth > MAX_DEPTH) throw error("Nesting too deep");
    if (position >= text.length()) throw error("Unexpected end");
    char c = text.charAt(position);
    return switch (c) {
      case '{' -> object(depth + 1);
      case '[' -> array(depth + 1);
      case '"' -> string();
      case 't' -> literal("true", Boolean.TRUE);
      case 'f' -> literal("false", Boolean.FALSE);
      case 'n' -> literal("null", null);
      default -> {
        if (c == '-' || c >= '0' && c <= '9') yield number();
        throw error("Unexpected character");
      }
    };
  }

  /**
   * Đọc object; báo lỗi khi khóa bị trùng.
   */
  private Map<String, Object> object(int depth) {
    Map<String, Object> result = new LinkedHashMap<>();
    position++;
    skipWhitespace();
    if (peek('}')) {
      position++;
      return result;
    }
    while (true) {
      skipWhitespace();
      if (!peek('"')) throw error("Expected key");
      String key = string();
      skipWhitespace();
      expect(':');
      skipWhitespace();
      if (result.containsKey(key)) throw error("Duplicate key");
      result.put(key, value(depth));
      skipWhitespace();
      if (peek(',')) {
        position++;
        continue;
      }
      expect('}');
      return result;
    }
  }

  /**
   * Đọc mảng.
   */
  private List<Object> array(int depth) {
    List<Object> result = new ArrayList<>();
    position++;
    skipWhitespace();
    if (peek(']')) {
      position++;
      return result;
    }
    while (true) {
      skipWhitespace();
      result.add(value(depth));
      skipWhitespace();
      if (peek(',')) {
        position++;
        continue;
      }
      expect(']');
      return result;
    }
  }

  /**
   * Đọc chuỗi có xử lý ký tự thoát, kể cả ký tự Unicode viết bằng mã hex 4 chữ số.
   */
  private String string() {
    StringBuilder out = new StringBuilder();
    position++;
    while (true) {
      if (position >= text.length()) throw error("Unterminated string");
      char c = text.charAt(position++);
      if (c == '"') return out.toString();
      if (c < 0x20) throw error("Control character in string");
      if (c != '\\') {
        out.append(c);
        continue;
      }
      if (position >= text.length()) throw error("Unterminated escape");
      char escape = text.charAt(position++);
      switch (escape) {
        case '"', '\\', '/' -> out.append(escape);
        case 'b' -> out.append('\b');
        case 'f' -> out.append('\f');
        case 'n' -> out.append('\n');
        case 'r' -> out.append('\r');
        case 't' -> out.append('\t');
        case 'u' -> {
          if (position + 4 > text.length()) throw error("Bad unicode escape");
          try {
            out.append((char) Integer.parseInt(text.substring(position, position + 4), 16));
          } catch (NumberFormatException e) {
            throw error("Bad unicode escape");
          }
          position += 4;
        }
        default -> throw error("Bad escape");
      }
    }
  }

  /**
   * Đọc số theo đúng ngữ pháp JSON rồi chuyển sang BigDecimal.
   */
  private BigDecimal number() {
    int start = position;
    if (peek('-')) position++;
    if (peek('0')) position++;
    else digits();
    if (peek('.')) {
      position++;
      digits();
    }
    if (peek('e') || peek('E')) {
      position++;
      if (peek('+') || peek('-')) position++;
      digits();
    }
    try {
      return new BigDecimal(text.substring(start, position));
    } catch (NumberFormatException e) {
      throw error("Bad number");
    }
  }

  /**
   * Đọc ít nhất một chữ số.
   */
  private void digits() {
    int start = position;
    while (position < text.length()
        && text.charAt(position) >= '0'
        && text.charAt(position) <= '9') position++;
    if (position == start) throw error("Expected digit");
  }

  /**
   * Đọc một từ khóa cố định như true, false hoặc null.
   */
  private Object literal(String word, Object result) {
    if (!text.startsWith(word, position)) throw error("Unexpected literal");
    position += word.length();
    return result;
  }

  /**
   * Bỏ qua khoảng trắng hợp lệ của JSON.
   */
  private void skipWhitespace() {
    while (position < text.length()) {
      char c = text.charAt(position);
      if (c != ' ' && c != '\n' && c != '\r' && c != '\t') return;
      position++;
    }
  }

  /**
   * Kiểm tra ký tự hiện tại.
   */
  private boolean peek(char c) {
    return position < text.length() && text.charAt(position) == c;
  }

  /**
   * Bắt buộc ký tự hiện tại đúng giá trị mong đợi.
   */
  private void expect(char c) {
    if (!peek(c)) throw error("Expected '" + c + "'");
    position++;
  }

  /**
   * Tạo lỗi kèm vị trí để dễ chẩn đoán.
   */
  private IllegalArgumentException error(String message) {
    return new IllegalArgumentException(message + " at " + position);
  }

  /**
   * Ghi một giá trị vào bộ đệm.
   */
  private static void append(StringBuilder out, Object value) {
    if (value == null) out.append("null");
    else if (value instanceof String s) quote(out, s);
    else if (value instanceof Boolean b) out.append(b);
    else if (value instanceof BigDecimal d) out.append(d.toPlainString());
    else if (value instanceof Double d) {
      if (!Double.isFinite(d)) throw new IllegalArgumentException("Non-finite number");
      out.append(d);
    } else if (value instanceof Float f) {
      if (!Float.isFinite(f)) throw new IllegalArgumentException("Non-finite number");
      out.append(f);
    } else if (value instanceof Number n) out.append(n);
    else if (value instanceof Map<?, ?> map) {
      out.append('{');
      boolean first = true;
      for (Map.Entry<?, ?> entry : map.entrySet()) {
        if (!first) out.append(',');
        first = false;
        quote(out, String.valueOf(entry.getKey()));
        out.append(':');
        append(out, entry.getValue());
      }
      out.append('}');
    } else if (value instanceof Collection<?> list) {
      out.append('[');
      boolean first = true;
      for (Object item : list) {
        if (!first) out.append(',');
        first = false;
        append(out, item);
      }
      out.append(']');
    } else throw new IllegalArgumentException("Unsupported JSON type " + value.getClass());
  }

  /**
   * Ghi chuỗi trong dấu ngoặc kép và thoát các ký tự đặc biệt.
   */
  private static void quote(StringBuilder out, String value) {
    out.append('"');
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        case '\b' -> out.append("\\b");
        case '\f' -> out.append("\\f");
        default -> {
          if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
          else out.append(c);
        }
      }
    }
    out.append('"');
  }
}

package group3.shared.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Tiện ích tạo dấu vân tay SHA-256 từ nhiều trường; mã hóa kèm độ dài và dấu riêng cho null để phân biệt các
 * tổ hợp dữ liệu.
 */
public final class Fingerprint {
  /**
   * Ẩn constructor vì lớp chỉ cung cấp các hàm tiện ích static.
   */
  private Fingerprint() {}

  /**
   * Ghép các trường kèm độ dài (null có dấu riêng), băm UTF-8 bằng SHA-256 và trả chuỗi hex.
   */
  public static String of(String... fields) {
    StringBuilder value = new StringBuilder();
    // Độ dài giúp phân biệt (ab, c) với (a, bc); -1 phân biệt null với chuỗi rỗng.
    for (String field : fields) value.append(field == null ? "-1:" : field.length() + ":" + field);
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(value.toString().getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}

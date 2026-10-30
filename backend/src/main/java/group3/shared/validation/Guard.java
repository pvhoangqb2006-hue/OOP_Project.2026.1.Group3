package group3.shared.validation;

import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Các hàm kiểm tra dữ liệu dùng chung; trả về giá trị hợp lệ/đã chuẩn hóa hoặc ném ValidationException.
 */
public final class Guard {

  // Mẫu kiểm tra cấu trúc email.
  private static final Pattern EMAIL = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
  // Mẫu số điện thoại gồm 10 chữ số và bắt đầu bằng 0.
  private static final Pattern PHONE = Pattern.compile("^0\\d{9}$");
  // Độ dài mật khẩu tối thiểu.
  private static final int MIN_PASSWORD_LENGTH = 6;

  /**
   * Ẩn constructor vì lớp chỉ cung cấp các hàm tiện ích static.
   */
  private Guard() {}

  /**
   * Bắt buộc giá trị khác null và trả lại đúng giá trị đó.
   */
  public static <T> T notNull(T value, String field) {
    if (value == null) {
      throw new ValidationException(field + " không được để trống");
    }
    return value;
  }

  /**
   * Bắt buộc chuỗi có nội dung, trả chuỗi đã bỏ khoảng trắng hai đầu.
   */
  public static String notBlank(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new ValidationException(field + " không được để trống");
    }
    return value.trim();
  }

  /**
   * Bắt buộc số nguyên hoặc số tiền lớn hơn 0 rồi trả giá trị hợp lệ.
   */
  public static int positive(int value, String field) {
    if (value <= 0) {
      throw new ValidationException(field + " phải lớn hơn 0");
    }
    return value;
  }

  /**
   * Bắt buộc số nguyên không âm.
   */
  public static int notNegative(int value, String field) {
    if (value < 0) {
      throw new ValidationException(field + " không được âm");
    }
    return value;
  }

  /**
   * Bắt buộc số nguyên hoặc số tiền lớn hơn 0 rồi trả giá trị hợp lệ.
   */
  public static Money positive(Money value, String field) {
    if (notNull(value, field).isZero()) {
      throw new ValidationException(field + " phải lớn hơn 0");
    }
    return value;
  }

  /**
   * Bỏ khoảng trắng, chuyển chữ thường và kiểm tra mẫu email.
   */
  public static String email(String value) {
    String email = notBlank(value, "Email").toLowerCase(Locale.ROOT);
    if (!EMAIL.matcher(email).matches()) {
      throw new ValidationException("Email không hợp lệ");
    }
    return email;
  }

  /**
   * Kiểm tra điện thoại gồm đúng 10 chữ số, bắt đầu bằng 0.
   */
  public static String phone(String value) {
    String phone = notBlank(value, "Số điện thoại");
    if (!PHONE.matcher(phone).matches()) {
      throw new ValidationException("Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0");
    }
    return phone;
  }

  /**
   * Bắt buộc mật khẩu có ít nhất 6 ký tự; giữ nguyên nội dung để băm.
   */
  public static String password(String value) {
    if (value == null || value.length() < MIN_PASSWORD_LENGTH) {
      throw new ValidationException("Mật khẩu phải có ít nhất " + MIN_PASSWORD_LENGTH + " ký tự");
    }
    return value;
  }
}

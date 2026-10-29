package group3.shared.validation;

import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Guard {

  private static final Pattern EMAIL = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
  private static final Pattern PHONE = Pattern.compile("^0\\d{9}$");
  private static final int MIN_PASSWORD_LENGTH = 6;

  private Guard() {}

  public static <T> T notNull(T value, String field) {
    if (value == null) {
      throw new ValidationException(field + " không được để trống");
    }
    return value;
  }

  public static String notBlank(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new ValidationException(field + " không được để trống");
    }
    return value.trim();
  }

  public static int positive(int value, String field) {
    if (value <= 0) {
      throw new ValidationException(field + " phải lớn hơn 0");
    }
    return value;
  }

  public static int notNegative(int value, String field) {
    if (value < 0) {
      throw new ValidationException(field + " không được âm");
    }
    return value;
  }

  public static Money positive(Money value, String field) {
    if (notNull(value, field).isZero()) {
      throw new ValidationException(field + " phải lớn hơn 0");
    }
    return value;
  }

  public static String email(String value) {
    String email = notBlank(value, "Email").toLowerCase(Locale.ROOT);
    if (!EMAIL.matcher(email).matches()) {
      throw new ValidationException("Email không hợp lệ");
    }
    return email;
  }

  public static String phone(String value) {
    String phone = notBlank(value, "Số điện thoại");
    if (!PHONE.matcher(phone).matches()) {
      throw new ValidationException("Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0");
    }
    return phone;
  }

  public static String password(String value) {
    if (value == null || value.length() < MIN_PASSWORD_LENGTH) {
      throw new ValidationException("Mật khẩu phải có ít nhất " + MIN_PASSWORD_LENGTH + " ký tự");
    }
    return value;
  }
}

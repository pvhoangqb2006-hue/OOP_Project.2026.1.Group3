package group3.shared.text;

import java.text.Normalizer;
import java.util.Locale;

public final class TextUtil {

  private TextUtil() {}

  public static String normalize(String text) {
    if (text == null) {
      return "";
    }
    String lower = text.toLowerCase(Locale.ROOT).replace('đ', 'd');
    String withoutAccents =
        Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    return withoutAccents.trim().replaceAll("\\s+", " ");
  }

  public static boolean containsIgnoreAccents(String text, String keyword) {
    return normalize(text).contains(normalize(keyword));
  }
}

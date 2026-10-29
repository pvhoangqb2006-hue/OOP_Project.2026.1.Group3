package group3.shared.crypto;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;

public final class Fingerprint {
  private Fingerprint() {}

  public static String of(String... fields) {
    StringBuilder value = new StringBuilder();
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

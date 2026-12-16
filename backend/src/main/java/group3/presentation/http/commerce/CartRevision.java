package group3.presentation.http.commerce;

import group3.shared.exception.ValidationException;

/** Converts the revision formats carried by REST headers and storefront forms. */
public final class CartRevision {
  private CartRevision() {}

  public static long parse(String value) {
    if (value == null || !value.matches("[0-9]+|\"[0-9]+\"")) {
      throw new ValidationException("INVALID_REVISION");
    }
    String text = value.startsWith("\"") ? value.substring(1, value.length() - 1) : value;
    try {
      return Long.parseLong(text);
    } catch (NumberFormatException e) {
      throw new ValidationException("INVALID_REVISION");
    }
  }

  public static long parseIfMatch(String value) {
    if (value != null && value.matches("\"[0-9]+-[0-9a-f]{64}\"")) {
      return parse(value.substring(1, value.indexOf('-')));
    }
    return parse(value);
  }
}

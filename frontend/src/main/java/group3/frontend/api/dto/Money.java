package group3.frontend.api.dto;

import java.math.BigDecimal;
import java.util.Locale;

public record Money(String amount, String currency) {
  public String display() {
    if (amount == null || amount.isBlank()) {
      return "Price unavailable";
    }
    BigDecimal value = new BigDecimal(amount);
    if ("VND".equalsIgnoreCase(currency) || currency == null || currency.isBlank()) {
      return String.format(Locale.forLanguageTag("vi-VN"), "%,.0f ₫", value);
    }
    return String.format(Locale.US, "%,.2f %s", value, currency);
  }
}

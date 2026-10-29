package group3.presentation.contract.common;

import group3.shared.money.Money;

public record MoneyResponse(String amount, String currency) {
  public static MoneyResponse of(Money m) {
    return new MoneyResponse(m.amount().toPlainString(), m.currency());
  }
}

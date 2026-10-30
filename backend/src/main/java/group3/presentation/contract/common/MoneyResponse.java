package group3.presentation.contract.common;

import group3.shared.money.Money;

/**
 * Dữ liệu tiền trả qua API; số tiền ở dạng chuỗi thập phân để giữ độ chính xác khi client đọc JSON.
 *
 * @param amount Số tiền thập phân chính xác.
 * @param currency Mã tiền tệ.
 */
public record MoneyResponse(String amount, String currency) {
  /**
   * Đổi BigDecimal sang chuỗi số tiền chính xác cùng mã tiền tệ.
   */
  public static MoneyResponse of(Money m) {
    return new MoneyResponse(m.amount().toPlainString(), m.currency());
  }
}

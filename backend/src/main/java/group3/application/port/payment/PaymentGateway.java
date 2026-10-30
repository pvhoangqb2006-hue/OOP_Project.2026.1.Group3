package group3.application.port.payment;

import group3.domain.order.PaymentMethod;
import group3.shared.money.Money;

/**
 * Hợp đồng cổng thanh toán. Bản triển khai phải chống thu/hoàn trùng theo khóa và phân biệt từ chối chắc chắn
 * với kết quả chưa xác định.
 */
public interface PaymentGateway {
  /**
   * Thu tiền theo phương thức và khóa chống trùng, trả mã giao dịch khi thành công.
   */
  String charge(Money amount, PaymentMethod method, String idempotencyKey);

  /**
   * Hoàn tiền cho giao dịch đã có, dùng khóa để chống hoàn lặp.
   */
  void refund(String transactionId, Money amount, String idempotencyKey);
}

package group3.presentation.contract.order;

import group3.domain.account.Address;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.presentation.contract.common.MoneyResponse;
import java.time.Instant;
import java.util.List;

/**
 * Dữ liệu đơn hàng trả qua API, gồm các dòng hàng, tổng tiền, trạng thái đơn/thanh toán, chế độ chạy và thời
 * điểm tạo.
 *
 * @param orderId ID đơn hàng.
 * @param status Trạng thái hiện tại.
 * @param mode Chế độ xử lý đơn, hiện là DEMO.
 * @param lines Các dòng hàng.
 * @param total Tổng số tiền.
 * @param paymentStatus Trạng thái thanh toán.
 * @param createdAt Thời điểm tạo.
 * @param paymentMethod Phương thức thanh toán.
 * @param subtotal Tiền hàng trước giảm giá.
 * @param discount Số tiền được giảm.
 * @param shippingFee Phí giao hàng.
 * @param voucherCode Mã voucher đã dùng, có thể null.
 * @param shippingAddress Địa chỉ giao hàng.
 * @param shipment Vận đơn, null khi chưa tạo.
 */
public record OrderResponse(
    String orderId,
    OrderStatus status,
    String mode,
    List<OrderItemResponse> lines,
    MoneyResponse total,
    PaymentStatus paymentStatus,
    Instant createdAt,
    PaymentMethod paymentMethod,
    MoneyResponse subtotal,
    MoneyResponse discount,
    MoneyResponse shippingFee,
    String voucherCode,
    Address shippingAddress,
    ShipmentResponse shipment) {
  /**
   * Ánh xạ đơn và các dòng theo tên/giá đã chốt, kèm trạng thái thanh toán.
   */
  public static OrderResponse of(Order o) {
    return new OrderResponse(
        o.getId(),
        o.getStatus(),
        o.getMode(),
        o.getItems().stream()
            .map(
                i ->
                    new OrderItemResponse(
                        i.getVariant().getId(),
                        i.getVariant().getProduct().getId(),
                        i.getProductName(),
                        MoneyResponse.of(i.getUnitPrice()),
                        i.getQuantity(),
                        MoneyResponse.of(i.getSubtotal())))
            .toList(),
        MoneyResponse.of(o.getTotal()),
        o.getPayment().getStatus(),
        o.getCreatedAt(),
        o.getPayment().getMethod(),
        MoneyResponse.of(o.getSubtotal()),
        MoneyResponse.of(o.getDiscount()),
        MoneyResponse.of(o.getShippingFee()),
        o.getVoucher() == null ? null : o.getVoucher().getCode(),
        o.getShippingAddress(),
        ShipmentResponse.of(o.getShipment()));
  }
}

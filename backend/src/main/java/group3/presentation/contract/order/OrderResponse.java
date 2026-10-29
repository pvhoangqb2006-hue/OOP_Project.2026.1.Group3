package group3.presentation.contract.order;

import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentStatus;
import group3.presentation.contract.common.MoneyResponse;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
    String orderId,
    OrderStatus status,
    String mode,
    List<OrderItemResponse> lines,
    MoneyResponse total,
    PaymentStatus paymentStatus,
    Instant createdAt) {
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
        o.getCreatedAt());
  }
}

package group3.frontend.api.dto;

import java.util.List;

public final class CommerceDtos {
  private CommerceDtos() {}

  public record CartItem(
      String skuId,
      String articleId,
      String title,
      int quantity,
      Money unitPrice,
      Money lineTotal,
      boolean purchasable) {}

  public record Cart(
      String cartId,
      String revision,
      List<CartItem> lines,
      Money total,
      String currency,
      String quoteToken,
      String quoteExpiresAt) {
    public int totalQuantity() {
      if (lines == null) {
        return 0;
      }
      return lines.stream().mapToInt(CartItem::quantity).sum();
    }

    public int quantityForSku(String skuId) {
      if (lines == null || skuId == null) {
        return 0;
      }
      return lines.stream()
          .filter(line -> skuId.equals(line.skuId()))
          .mapToInt(CartItem::quantity)
          .findFirst()
          .orElse(0);
    }

    public boolean hasUnpurchasableLines() {
      return lines != null && lines.stream().anyMatch(line -> !line.purchasable());
    }
  }

  public record CartSnapshot(Cart cart, String etag) {
    public String ifMatchValue() {
      if (etag != null && !etag.isBlank()) {
        return etag;
      }
      return cart == null || cart.revision() == null ? "0" : cart.revision();
    }
  }

  public record UpdateCartItemRequest(int quantity) {}

  public record Address(String receiverName, String phone, String street, String city) {}

  public record CheckoutRequest(
      String expectedCartRevision,
      String quoteToken,
      Address address,
      String paymentMethod,
      String voucherCode) {}

  public record OrderItem(
      String skuId,
      String articleId,
      String title,
      Money unitPrice,
      int quantity,
      Money lineTotal) {}

  public record Shipment(String trackingNumber, String carrier, String createdAt) {}

  public record Order(
      String orderId,
      String status,
      String mode,
      List<OrderItem> lines,
      Money total,
      String paymentStatus,
      String createdAt,
      String paymentMethod,
      Money subtotal,
      Money discount,
      Money shippingFee,
      String voucherCode,
      Address shippingAddress,
      Shipment shipment) {}

  public record OrderPage(List<Order> items, String nextCursor) {}

  public record ReasonRequest(String reason) {}

  public record Refund(
      String refundId,
      String orderId,
      String reason,
      String status,
      String note,
      Money amount,
      String createdAt) {}

  public record RefundPage(List<Refund> items, String nextCursor) {}
}

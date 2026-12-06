package group3.frontend.api;

import group3.frontend.api.ApiClient.ApiResponse;
import group3.frontend.api.dto.CommerceDtos.Cart;
import group3.frontend.api.dto.CommerceDtos.CartSnapshot;
import group3.frontend.api.dto.CommerceDtos.CheckoutRequest;
import group3.frontend.api.dto.CommerceDtos.Order;
import group3.frontend.api.dto.CommerceDtos.OrderPage;
import group3.frontend.api.dto.CommerceDtos.ReasonRequest;
import group3.frontend.api.dto.CommerceDtos.Refund;
import group3.frontend.api.dto.CommerceDtos.RefundPage;
import group3.frontend.api.dto.CommerceDtos.UpdateCartItemRequest;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;

public final class CommerceApi {
  private final ApiClient client;

  public CommerceApi(ApiClient client) {
    this.client = Objects.requireNonNull(client, "client");
  }

  public CartSnapshot getCart() throws IOException, InterruptedException {
    ApiResponse<Cart> response = client.getWithResponse("cart", Cart.class);
    return new CartSnapshot(response.body(), response.etag().orElse(null));
  }

  public CartSnapshot setCartItemQuantity(
      String skuId, int quantity, String ifMatch, String idempotencyKey)
      throws IOException, InterruptedException {
    ApiResponse<Cart> response =
        client.putWithResponse(
            "cart/items/" + ApiClient.encodePathSegment(skuId),
            new UpdateCartItemRequest(quantity),
            Cart.class,
            Map.of(
                "If-Match", Objects.requireNonNull(ifMatch, "ifMatch"),
                "Idempotency-Key", Objects.requireNonNull(idempotencyKey, "idempotencyKey")));
    return new CartSnapshot(response.body(), response.etag().orElse(null));
  }

  public CartSnapshot removeCartItem(String skuId, String ifMatch, String idempotencyKey)
      throws IOException, InterruptedException {
    ApiResponse<Cart> response =
        client.deleteWithResponse(
            "cart/items/" + ApiClient.encodePathSegment(skuId),
            Cart.class,
            Map.of(
                "If-Match", Objects.requireNonNull(ifMatch, "ifMatch"),
                "Idempotency-Key", Objects.requireNonNull(idempotencyKey, "idempotencyKey")));
    return new CartSnapshot(response.body(), response.etag().orElse(null));
  }

  public Order placeOrder(CheckoutRequest request, String idempotencyKey)
      throws IOException, InterruptedException {
    return client.post(
        "orders",
        Objects.requireNonNull(request, "request"),
        Order.class,
        Map.of("Idempotency-Key", Objects.requireNonNull(idempotencyKey, "idempotencyKey")));
  }

  public OrderPage listMyOrders(String cursor, int limit)
      throws IOException, InterruptedException {
    StringBuilder path = new StringBuilder("orders?limit=").append(limit);
    if (cursor != null && !cursor.isBlank()) {
      path.append("&cursor=").append(ApiClient.encodeQuery(cursor));
    }
    return client.get(path.toString(), OrderPage.class);
  }

  public Order getMyOrder(String orderId) throws IOException, InterruptedException {
    return client.get("orders/" + ApiClient.encodePathSegment(orderId), Order.class);
  }

  public Order retryOrderPayment(String orderId) throws IOException, InterruptedException {
    return client.post(
        "orders/" + ApiClient.encodePathSegment(orderId) + "/payment", null, Order.class);
  }

  public Order cancelMyOrder(String orderId) throws IOException, InterruptedException {
    return client.post(
        "orders/" + ApiClient.encodePathSegment(orderId) + "/cancel", null, Order.class);
  }

  public Refund requestRefund(String orderId, String reason)
      throws IOException, InterruptedException {
    return client.post(
        "orders/" + ApiClient.encodePathSegment(orderId) + "/refund-requests",
        new ReasonRequest(reason),
        Refund.class);
  }

  public RefundPage listMyRefundRequests() throws IOException, InterruptedException {
    return client.get("refund-requests", RefundPage.class);
  }
}

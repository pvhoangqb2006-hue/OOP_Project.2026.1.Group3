package group3.presentation.http.commerce;

import group3.application.cart.CartService;
import group3.application.order.OrderService;
import group3.domain.cart.Cart;
import group3.presentation.contract.cart.CartResponse;
import group3.presentation.contract.cart.UpdateCartItemRequest;
import group3.presentation.contract.common.PageResponse;
import group3.presentation.contract.order.CheckoutRequest;
import group3.presentation.contract.order.OrderResponse;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.ValidationException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API giỏ hàng và đơn hàng; dùng If-Match để kiểm tra phiên bản giỏ và Idempotency-Key để chống thực thi
 * yêu cầu trùng.
 */
@RestController
@RequestMapping("/api/v1")
public final class CommerceController {
  // Dịch vụ giỏ hàng.
  private final CartService carts;
  // Dịch vụ đặt hàng, tra cứu và hủy đơn.
  private final OrderService orders;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public CommerceController(CartService carts, OrderService orders) {
    this.carts = carts;
    this.orders = orders;
  }

  /**
   * Trả giỏ cùng báo giá mới và ETag chứa revision để client dùng cho If-Match.
   */
  @GetMapping("/cart")
  public ResponseEntity<CartResponse> cart() {
    var result = carts.quotedCart();
    CartResponse body = CartResponse.of(result.cart(), result.quote());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .eTag(body.revision() + "-" + Fingerprint.of(body.toString()))
        .body(body);
  }

  /**
   * Đặt số lượng SKU từ JSON, kiểm tra If-Match và chống trùng theo Idempotency-Key; trả ETag mới.
   */
  @PutMapping("/cart/items/{skuId}")
  public ResponseEntity<CartResponse> set(
      @PathVariable String skuId,
      @RequestBody UpdateCartItemRequest input,
      @RequestHeader("If-Match") String revision,
      @RequestHeader("Idempotency-Key") String key) {
    Cart cart = carts.setQuantity(skuId, input.quantity(), cartRevision(revision), key);
    return ResponseEntity.ok().eTag("" + cart.getRevision()).body(CartResponse.of(cart, null));
  }

  /**
   * Xóa SKU theo If-Match và Idempotency-Key, trả giỏ cùng ETag hiện hành.
   */
  @DeleteMapping("/cart/items/{skuId}")
  public ResponseEntity<CartResponse> remove(
      @PathVariable String skuId,
      @RequestHeader("If-Match") String revision,
      @RequestHeader("Idempotency-Key") String key) {
    Cart cart = carts.removeFromCart(skuId, cartRevision(revision), key);
    return ResponseEntity.ok().eTag("" + cart.getRevision()).body(CartResponse.of(cart, null));
  }

  /**
   * Kiểm tra địa chỉ/phương thức, chuyển dữ liệu checkout sang dịch vụ và trả HTTP 201 cùng đơn.
   */
  @PostMapping("/orders")
  public ResponseEntity<OrderResponse> place(
      @RequestBody CheckoutRequest input, @RequestHeader("Idempotency-Key") String key) {
    if (input.address() == null || input.paymentMethod() == null)
      throw new ValidationException("INVALID_INPUT");
    return ResponseEntity.status(201)
        .body(
            OrderResponse.of(
                orders.placeOrder(
                    input.quoteToken(),
                    revision(input.expectedCartRevision()),
                    input.address(),
                    input.paymentMethod(),
                    input.voucherCode(),
                    key)));
  }

  /**
   * Trả một trang đơn của khách hàng, mới nhất trước; dùng next_cursor để lấy trang tiếp theo.
   */
  @GetMapping("/orders")
  public PageResponse<OrderResponse> orders(
      @RequestParam(defaultValue = "20") int limit,
      @RequestParam(required = false) String cursor) {
    var page = orders.viewOrders(cursor, limit);
    return new PageResponse<>(
        page.items().stream().map(OrderResponse::of).toList(), page.nextCursor());
  }

  /**
   * Trả chi tiết đơn sau khi dịch vụ kiểm tra chủ sở hữu.
   */
  @GetMapping("/orders/{id}")
  public OrderResponse order(@PathVariable String id) {
    return OrderResponse.of(orders.viewOrderDetails(id));
  }

  /**
   * Thanh toán lại đơn trả trước đang chờ hoặc vừa bị từ chối, trong thời hạn báo giá; trả đơn sau khi xử lý.
   */
  @PostMapping("/orders/{id}/payment")
  public OrderResponse pay(@PathVariable String id) {
    orders.processPayment(id);
    return OrderResponse.of(orders.viewOrderDetails(id));
  }

  /**
   * Yêu cầu hủy đơn rồi đọc lại kết quả hiện tại để trả cho client.
   */
  @PostMapping("/orders/{id}/cancel")
  public OrderResponse cancel(@PathVariable String id) {
    orders.cancelOrder(id);
    return OrderResponse.of(orders.viewOrderDetails(id));
  }

  /**
   * Bỏ dấu ngoặc kép của ETag, kiểm tra chuỗi số không âm và chuyển sang long; báo lỗi nếu sai/tràn số.
   */
  private long revision(String value) {
    if (value == null) throw new ValidationException("INVALID_REVISION");
    if (!value.matches("[0-9]+|\"[0-9]+\"")) throw new ValidationException("INVALID_REVISION");
    String text = value.startsWith("\"") ? value.substring(1, value.length() - 1) : value;
    try {
      return Long.parseLong(text);
    } catch (NumberFormatException e) {
      throw new ValidationException("INVALID_REVISION");
    }
  }

  private long cartRevision(String value) {
    if (value.matches("\"[0-9]+-[0-9a-f]{64}\"")) {
      return revision(value.substring(1, value.indexOf('-')));
    }
    return revision(value);
  }
}

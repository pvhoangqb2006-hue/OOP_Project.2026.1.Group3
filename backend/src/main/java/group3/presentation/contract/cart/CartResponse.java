package group3.presentation.contract.cart;

import group3.domain.cart.Cart;
import group3.domain.cart.PriceQuote;
import group3.presentation.contract.common.MoneyResponse;
import java.time.Instant;
import java.util.List;

/**
 * Dữ liệu giỏ hàng trả qua API, kèm revision và báo giá nếu có. Client dùng quoteToken và hạn báo giá khi đặt
 * hàng.
 *
 * @param cartId ID giỏ hàng.
 * @param revision Phiên bản giỏ dưới dạng chuỗi.
 * @param lines Các dòng hàng.
 * @param total Tổng số tiền.
 * @param currency Mã tiền tệ.
 * @param quoteToken ID báo giá, có thể null khi không phát hành báo giá.
 * @param quoteExpiresAt Thời điểm báo giá hết hạn, có thể null khi không có báo giá.
 */
public record CartResponse(
    String cartId,
    String revision,
    List<CartItemResponse> lines,
    MoneyResponse total,
    String currency,
    String quoteToken,
    Instant quoteExpiresAt) {
  /**
   * Ánh xạ các dòng theo giá hiện tại và tồn kho; gắn token/hạn báo giá nếu có.
   */
  public static CartResponse of(Cart cart, PriceQuote quote) {
    return new CartResponse(
        cart.getId(),
        "" + cart.getRevision(),
        cart.getItems().stream()
            .map(
                i ->
                    new CartItemResponse(
                        i.getVariant().getId(),
                        i.getVariant().getProduct().getId(),
                        i.getVariant().getProduct().getName(),
                        i.getQuantity(),
                        MoneyResponse.of(i.getVariant().getProduct().getPrice()),
                        MoneyResponse.of(i.getSubtotal()),
                        i.getVariant().isInStock()
                            && i.getVariant().getStock() >= i.getQuantity()))
            .toList(),
        MoneyResponse.of(cart.getTotal()),
        cart.getTotal().currency(),
        quote == null ? null : quote.getId(),
        quote == null ? null : quote.getExpiresAt());
  }
}

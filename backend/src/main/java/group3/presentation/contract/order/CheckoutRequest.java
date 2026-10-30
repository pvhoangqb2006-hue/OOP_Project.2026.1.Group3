package group3.presentation.contract.order;

import group3.domain.account.Address;
import group3.domain.order.PaymentMethod;

/**
 * Dữ liệu đặt hàng gồm phiên bản giỏ mong đợi, mã báo giá, địa chỉ, phương thức trả tiền và mã giảm giá tùy
 * chọn.
 *
 * @param expectedCartRevision Phiên bản giỏ mà client đã xem trước khi đặt hàng.
 * @param quoteToken ID báo giá bắt buộc, lấy từ lần xem giỏ trước khi đặt hàng.
 * @param address Địa chỉ giao hàng.
 * @param paymentMethod Phương thức thanh toán.
 * @param voucherCode Mã giảm giá tùy chọn.
 */
public record CheckoutRequest(
    String expectedCartRevision,
    String quoteToken,
    Address address,
    PaymentMethod paymentMethod,
    String voucherCode) {}

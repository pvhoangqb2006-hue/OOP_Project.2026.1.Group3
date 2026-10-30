package group3.presentation.contract.cart;

/**
 * Dữ liệu JSON đặt số lượng cho một SKU trong giỏ; phiên bản giỏ và khóa chống trùng được gửi qua header.
 *
 * @param quantity Số lượng của dòng hoặc số lượng đã bán.
 */
public record UpdateCartItemRequest(int quantity) {}

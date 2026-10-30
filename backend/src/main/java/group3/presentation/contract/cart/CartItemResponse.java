package group3.presentation.contract.cart;

import group3.presentation.contract.common.MoneyResponse;

/**
 * Dữ liệu một dòng giỏ hàng, gồm SKU, sản phẩm, số lượng, giá hiện tại, thành tiền và khả năng mua.
 *
 * @param skuId ID biến thể bán hàng.
 * @param articleId ID sản phẩm.
 * @param title Tên sản phẩm.
 * @param quantity Số lượng của dòng hoặc số lượng đã bán.
 * @param unitPrice Đơn giá của một sản phẩm.
 * @param lineTotal Thành tiền của dòng hàng.
 * @param purchasable Có thể mua theo trạng thái và tồn kho hiện tại hay không.
 */
public record CartItemResponse(
    String skuId,
    String articleId,
    String title,
    int quantity,
    MoneyResponse unitPrice,
    MoneyResponse lineTotal,
    boolean purchasable) {}

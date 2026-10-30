package group3.presentation.contract.order;

import group3.presentation.contract.common.MoneyResponse;

/**
 * Dữ liệu dòng đơn hàng, sử dụng đơn giá và tên sản phẩm đã chốt khi tạo đơn.
 *
 * @param skuId ID biến thể bán hàng.
 * @param articleId ID sản phẩm.
 * @param title Tên sản phẩm.
 * @param unitPrice Đơn giá của một sản phẩm.
 * @param quantity Số lượng của dòng hoặc số lượng đã bán.
 * @param lineTotal Thành tiền của dòng hàng.
 */
public record OrderItemResponse(
    String skuId,
    String articleId,
    String title,
    MoneyResponse unitPrice,
    int quantity,
    MoneyResponse lineTotal) {}

package group3.presentation.contract.catalog;

import group3.presentation.contract.common.MoneyResponse;

/**
 * Dữ liệu một biến thể bán hàng gồm ID SKU, kích cỡ, màu, giá và số lượng có sẵn.
 *
 * @param skuId ID biến thể bán hàng.
 * @param size Kích cỡ biến thể.
 * @param color Màu sắc biến thể.
 * @param price Giá bán.
 * @param availability Trạng thái còn hàng để hiển thị.
 * @param availableQuantity Số lượng tồn kho của biến thể.
 */
public record SkuResponse(
    String skuId,
    String size,
    String color,
    MoneyResponse price,
    String availability,
    int availableQuantity) {}

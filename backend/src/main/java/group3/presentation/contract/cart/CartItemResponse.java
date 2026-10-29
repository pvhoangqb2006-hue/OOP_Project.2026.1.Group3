package group3.presentation.contract.cart;

import group3.presentation.contract.common.MoneyResponse;

public record CartItemResponse(
    String skuId,
    String articleId,
    String title,
    int quantity,
    MoneyResponse unitPrice,
    MoneyResponse lineTotal,
    boolean purchasable) {}

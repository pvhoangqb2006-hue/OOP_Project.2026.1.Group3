package group3.presentation.contract.order;

import group3.presentation.contract.common.MoneyResponse;

public record OrderItemResponse(
    String skuId,
    String articleId,
    String title,
    MoneyResponse unitPrice,
    int quantity,
    MoneyResponse lineTotal) {}

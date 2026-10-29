package group3.presentation.contract.catalog;

import group3.presentation.contract.common.MoneyResponse;

public record SkuResponse(
    String skuId,
    String size,
    String color,
    MoneyResponse price,
    String availability,
    int availableQuantity) {}

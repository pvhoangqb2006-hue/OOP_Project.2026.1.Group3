package group3.presentation.contract.catalog;

import java.math.BigDecimal;

/**
 * Dữ liệu JSON đề xuất giá mới cho sản phẩm.
 *
 * @param newPrice Giá mới VND.
 */
public record ChangePriceRequest(BigDecimal newPrice) {}

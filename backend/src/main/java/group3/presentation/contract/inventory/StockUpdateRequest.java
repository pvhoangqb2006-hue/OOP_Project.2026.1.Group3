package group3.presentation.contract.inventory;

/**
 * Dữ liệu JSON đề xuất đặt lại số tồn của SKU.
 *
 * @param quantity Số tồn mới, không âm.
 */
public record StockUpdateRequest(int quantity) {}

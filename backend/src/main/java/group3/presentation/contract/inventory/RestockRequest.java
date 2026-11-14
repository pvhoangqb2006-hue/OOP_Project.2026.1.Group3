package group3.presentation.contract.inventory;

/**
 * Dữ liệu JSON đề xuất nhập thêm hàng cho SKU.
 *
 * @param quantity Số lượng nhập, lớn hơn 0.
 * @param supplier Nhà cung cấp.
 */
public record RestockRequest(int quantity, String supplier) {}

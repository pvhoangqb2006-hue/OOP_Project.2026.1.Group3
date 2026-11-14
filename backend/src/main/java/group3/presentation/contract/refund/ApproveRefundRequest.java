package group3.presentation.contract.refund;

/**
 * Dữ liệu JSON tùy chọn khi quản lý duyệt hoàn tiền.
 *
 * @param note Ghi chú duyệt, có thể null.
 */
public record ApproveRefundRequest(String note) {}

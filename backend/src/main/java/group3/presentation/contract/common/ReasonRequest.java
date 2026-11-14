package group3.presentation.contract.common;

/**
 * Dữ liệu JSON chỉ gồm lý do, dùng khi từ chối yêu cầu thay đổi, từ chối hoàn tiền hoặc gửi yêu cầu hoàn tiền.
 *
 * @param reason Lý do bắt buộc.
 */
public record ReasonRequest(String reason) {}

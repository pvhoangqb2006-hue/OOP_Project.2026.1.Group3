package group3.presentation.contract.refund;

import group3.domain.approval.RequestStatus;
import group3.domain.refund.RefundRequest;
import group3.presentation.contract.common.MoneyResponse;
import java.time.Instant;

/**
 * Dữ liệu yêu cầu hoàn tiền trả qua API.
 *
 * @param refundId ID yêu cầu hoàn tiền.
 * @param orderId ID đơn hàng.
 * @param reason Lý do khách hàng gửi.
 * @param status Trạng thái xử lý.
 * @param note Ghi chú của quản lý, có thể null.
 * @param amount Số tiền của đơn.
 * @param createdAt Thời điểm gửi yêu cầu.
 */
public record RefundResponse(
    String refundId,
    String orderId,
    String reason,
    RequestStatus status,
    String note,
    MoneyResponse amount,
    Instant createdAt) {
  /**
   * Ánh xạ yêu cầu hoàn tiền.
   */
  public static RefundResponse of(RefundRequest r) {
    return new RefundResponse(
        r.getId(),
        r.getOrder().getId(),
        r.getReason(),
        r.getStatus(),
        r.getNote(),
        MoneyResponse.of(r.getOrder().getTotal()),
        r.getCreatedAt());
  }
}

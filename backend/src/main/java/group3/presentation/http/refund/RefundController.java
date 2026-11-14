package group3.presentation.http.refund;

import group3.application.refund.RefundService;
import group3.presentation.contract.common.PageResponse;
import group3.presentation.contract.common.ReasonRequest;
import group3.presentation.contract.refund.ApproveRefundRequest;
import group3.presentation.contract.refund.RefundResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API hoàn tiền: khách hàng gửi và xem yêu cầu của mình; quản lý xem, duyệt hoặc từ chối.
 */
@RestController
@RequestMapping("/api/v1")
public final class RefundController {
  // Dịch vụ yêu cầu và xử lý hoàn tiền.
  private final RefundService refunds;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public RefundController(RefundService refunds) {
    this.refunds = refunds;
  }

  /**
   * Gửi yêu cầu hoàn tiền cho đơn đã giao của chính khách hàng và trả HTTP 201.
   */
  @PostMapping("/orders/{orderId}/refund-requests")
  public ResponseEntity<RefundResponse> request(
      @PathVariable String orderId, @RequestBody ReasonRequest input) {
    return ResponseEntity.status(201)
        .body(RefundResponse.of(refunds.requestRefund(orderId, input.reason())));
  }

  /**
   * Trả các yêu cầu hoàn tiền của khách hàng hiện tại.
   */
  @GetMapping("/refund-requests")
  public PageResponse<RefundResponse> mine() {
    return new PageResponse<>(
        refunds.viewMyRefundRequests().stream().map(RefundResponse::of).toList(), null);
  }

  /**
   * Cho quản lý xem toàn bộ yêu cầu hoàn tiền.
   */
  @GetMapping("/admin/refund-requests")
  public PageResponse<RefundResponse> all() {
    return new PageResponse<>(
        refunds.viewRefundRequests().stream().map(RefundResponse::of).toList(), null);
  }

  /**
   * Duyệt hoàn tiền, ghi chú là tùy chọn.
   */
  @PostMapping("/admin/refund-requests/{id}/approve")
  public ResponseEntity<Void> approve(
      @PathVariable String id, @RequestBody(required = false) ApproveRefundRequest input) {
    refunds.approveRefund(id, input == null ? null : input.note());
    return ResponseEntity.noContent().build();
  }

  /**
   * Từ chối hoàn tiền kèm lý do.
   */
  @PostMapping("/admin/refund-requests/{id}/reject")
  public ResponseEntity<Void> reject(@PathVariable String id, @RequestBody ReasonRequest input) {
    refunds.rejectRefund(id, input.reason());
    return ResponseEntity.noContent().build();
  }
}

package group3.presentation.http.approval;

import group3.application.approval.ApprovalService;
import group3.presentation.contract.approval.ChangeRequestResponse;
import group3.presentation.contract.common.PageResponse;
import group3.presentation.contract.common.ReasonRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API để quản lý xem và duyệt/từ chối các yêu cầu thay đổi sản phẩm, giá và kho.
 */
@RestController
@RequestMapping("/api/v1/admin/change-requests")
public final class ApprovalController {
  // Dịch vụ duyệt yêu cầu thay đổi.
  private final ApprovalService approvals;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ApprovalController(ApprovalService approvals) {
    this.approvals = approvals;
  }

  /**
   * Trả các yêu cầu đang chờ duyệt.
   */
  @GetMapping
  public PageResponse<ChangeRequestResponse> pending() {
    return new PageResponse<>(
        approvals.pending().stream().map(ChangeRequestResponse::of).toList(), null);
  }

  /**
   * Duyệt và áp dụng yêu cầu.
   */
  @PostMapping("/{id}/approve")
  public ResponseEntity<Void> approve(@PathVariable String id) {
    approvals.approve(id);
    return ResponseEntity.noContent().build();
  }

  /**
   * Từ chối yêu cầu kèm lý do.
   */
  @PostMapping("/{id}/reject")
  public ResponseEntity<Void> reject(@PathVariable String id, @RequestBody ReasonRequest input) {
    approvals.reject(id, input.reason());
    return ResponseEntity.noContent().build();
  }
}

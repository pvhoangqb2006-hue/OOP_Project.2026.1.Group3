package group3.domain.refund;

import group3.domain.account.Manager;
import group3.domain.approval.RequestStatus;
import group3.domain.common.BaseEntity;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;
import java.time.Instant;

/**
 * Yêu cầu hoàn tiền cho đơn đã giao, lưu lý do, trạng thái và người duyệt. Lớp này ghi nhận quyết định; thao
 * tác hoàn tiền do dịch vụ điều phối.
 */
public class RefundRequest extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Đơn hàng cần hoàn tiền.
  private final Order order;
  // Lý do khách hàng yêu cầu hoàn tiền.
  private final String reason;
  // Thời điểm tạo đối tượng.
  private final Instant createdAt = Instant.now();
  // Trạng thái hiện tại của đối tượng.
  private RequestStatus status = RequestStatus.PENDING;
  // ID quản lý xử lý yêu cầu.
  private String reviewerId;
  // Ghi chú hoặc lý do xử lý.
  private String note;
  // ID quản lý đang duyệt trong lúc chờ cổng thanh toán trả kết quả hoàn tiền.
  private String pendingReviewerId;
  // Ghi chú duyệt được giữ tạm cho tới khi hoàn tiền xong.
  private String pendingNote;

  /**
   * Chỉ tạo yêu cầu cho đơn đã giao và bắt buộc khách hàng cung cấp lý do.
   */
  public RefundRequest(Order order, String reason) {
    super();
    this.order = Guard.notNull(order, "Đơn hàng");
    if (order.getStatus() != OrderStatus.DELIVERED) {
      throw new BusinessRuleException("Chỉ yêu cầu hoàn tiền được cho đơn hàng đã giao");
    }
    this.reason = Guard.notBlank(reason, "Lý do hoàn tiền");
  }

  /**
   * Ghi nhận quản lý duyệt yêu cầu đang chờ cùng ghi chú; không tự gọi cổng hoàn tiền.
   */
  public void approve(Manager manager, String note) {
    Guard.notNull(manager, "Quản lý");
    checkPending();
    this.status = RequestStatus.APPROVED;
    this.reviewerId = manager.getId();
    this.note = note;
  }

  /**
   * Từ chối yêu cầu đang chờ, bắt buộc lý do và ghi ID người duyệt.
   */
  public void reject(Manager manager, String reason) {
    Guard.notNull(manager, "Quản lý");
    checkPending();
    this.note = Guard.notBlank(reason, "Lý do từ chối");
    this.status = RequestStatus.REJECTED;
    this.reviewerId = manager.getId();
  }

  /**
   * Kiểm tra yêu cầu hoàn tiền chưa được xử lý.
   */
  public boolean isPending() {
    return status == RequestStatus.PENDING;
  }

  /**
   * Ngăn xử lý lại yêu cầu hoàn tiền đã có quyết định.
   */
  private void checkPending() {
    if (!isPending()) {
      throw new BusinessRuleException("Yêu cầu hoàn tiền này đã được xử lý");
    }
  }

  /**
   * Trả đơn hàng cần hoàn tiền.
   */
  public Order getOrder() {
    return order;
  }

  /**
   * Trả lý do yêu cầu hoàn tiền.
   */
  public String getReason() {
    return reason;
  }

  /**
   * Trả thời điểm tạo.
   */
  public Instant getCreatedAt() {
    return createdAt;
  }

  /**
   * Trả trạng thái hiện tại.
   */
  public RequestStatus getStatus() {
    return status;
  }

  /**
   * Trả ID quản lý đã xử lý.
   */
  public String getReviewerId() {
    return reviewerId;
  }

  /**
   * Ghi kết quả duyệt bằng ID quản lý sau khi dịch vụ hoàn tiền hoàn tất.
   */
  public void approveById(String id, String note) {
    checkPending();
    this.reviewerId = Guard.notBlank(id, "Reviewer");
    this.note = note;
    this.status = RequestStatus.APPROVED;
  }

  /**
   * Trả ghi chú xử lý.
   */
  public String getNote() {
    return note;
  }

  /**
   * Ghi lại người duyệt và ghi chú khi bắt đầu hoàn tiền để bộ đối soát có thể hoàn tất nếu kết quả bị mất.
   */
  public void beginApproval(String reviewerId, String approvalNote) {
    checkPending();
    pendingReviewerId = Guard.notBlank(reviewerId, "Reviewer");
    pendingNote = approvalNote;
  }

  /**
   * Bỏ thông tin duyệt tạm khi cổng thanh toán từ chối chắc chắn.
   */
  public void cancelApproval() {
    pendingReviewerId = null;
    pendingNote = null;
  }

  /**
   * Hoàn tất duyệt bằng người duyệt và ghi chú đã giữ tạm.
   */
  public void completeApproval() {
    approveById(Guard.notBlank(pendingReviewerId, "Reviewer"), pendingNote);
    cancelApproval();
  }

  /**
   * Trả ID quản lý đang duyệt, null nếu chưa bắt đầu hoàn tiền.
   */
  public String getPendingReviewerId() {
    return pendingReviewerId;
  }
}

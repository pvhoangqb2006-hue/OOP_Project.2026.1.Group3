package group3.domain.refund;

import group3.domain.account.Manager;
import group3.domain.approval.RequestStatus;
import group3.domain.common.BaseEntity;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;
import java.time.Instant;

public class RefundRequest extends BaseEntity {

  private final Order order;
  private final String reason;
  private final Instant createdAt = Instant.now();
  private RequestStatus status = RequestStatus.PENDING;
  private String reviewerId;
  private String note;

  public RefundRequest(Order order, String reason) {
    super();
    this.order = Guard.notNull(order, "Đơn hàng");
    if (order.getStatus() != OrderStatus.DELIVERED) {
      throw new BusinessRuleException("Chỉ yêu cầu hoàn tiền được cho đơn hàng đã giao");
    }
    this.reason = Guard.notBlank(reason, "Lý do hoàn tiền");
  }

  public void approve(Manager manager, String note) {
    Guard.notNull(manager, "Quản lý");
    checkPending();
    this.status = RequestStatus.APPROVED;
    this.reviewerId = manager.getId();
    this.note = note;
  }

  public void reject(Manager manager, String reason) {
    Guard.notNull(manager, "Quản lý");
    checkPending();
    this.note = Guard.notBlank(reason, "Lý do từ chối");
    this.status = RequestStatus.REJECTED;
    this.reviewerId = manager.getId();
  }

  public boolean isPending() {
    return status == RequestStatus.PENDING;
  }

  private void checkPending() {
    if (!isPending()) {
      throw new BusinessRuleException("Yêu cầu hoàn tiền này đã được xử lý");
    }
  }

  public Order getOrder() {
    return order;
  }

  public String getReason() {
    return reason;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public RequestStatus getStatus() {
    return status;
  }

  public String getReviewerId() {
    return reviewerId;
  }

  public void approveById(String id, String note) {
    checkPending();
    this.reviewerId = Guard.notBlank(id, "Reviewer");
    this.note = note;
    this.status = RequestStatus.APPROVED;
  }

  public String getNote() {
    return note;
  }
}

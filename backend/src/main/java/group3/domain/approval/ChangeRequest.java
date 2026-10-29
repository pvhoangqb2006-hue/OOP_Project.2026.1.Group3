package group3.domain.approval;

import group3.domain.account.Manager;
import group3.domain.account.Staff;
import group3.domain.catalog.Product;
import group3.domain.common.BaseEntity;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;
import java.time.Instant;

public abstract class ChangeRequest extends BaseEntity {

  private final Staff requester;
  private final Instant createdAt = Instant.now();
  private RequestStatus status = RequestStatus.PENDING;
  private Manager reviewer;
  private String note;

  protected ChangeRequest(Staff requester) {
    super();
    this.requester = Guard.notNull(requester, "Nhân viên");
  }

  public abstract Product getProduct();

  public abstract String getDescription();

  protected abstract void apply();

  protected void onRejected() {}

  public final void approve(Manager manager) {
    Guard.notNull(manager, "Quản lý");
    checkPending();
    apply();
    finish(RequestStatus.APPROVED, manager, null);
  }

  public final void reject(Manager manager, String reason) {
    Guard.notNull(manager, "Quản lý");
    checkPending();
    String validReason = Guard.notBlank(reason, "Lý do từ chối");
    onRejected();
    finish(RequestStatus.REJECTED, manager, validReason);
  }

  public boolean isPending() {
    return status == RequestStatus.PENDING;
  }

  private void checkPending() {
    if (!isPending()) {
      throw new BusinessRuleException("Yêu cầu này đã được xử lý");
    }
  }

  private void finish(RequestStatus newStatus, Manager manager, String note) {
    this.status = newStatus;
    this.reviewer = manager;
    this.note = note;
  }

  public Staff getRequester() {
    return requester;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public RequestStatus getStatus() {
    return status;
  }

  public Manager getReviewer() {
    return reviewer;
  }

  public String getNote() {
    return note;
  }

  @Override
  public String toString() {
    return getDescription();
  }
}

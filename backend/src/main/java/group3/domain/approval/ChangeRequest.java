package group3.domain.approval;

import group3.domain.account.Manager;
import group3.domain.account.Staff;
import group3.domain.catalog.Product;
import group3.domain.common.BaseEntity;
import group3.shared.exception.BusinessRuleException;
import group3.shared.validation.Guard;
import java.time.Instant;

/**
 * Khuôn mẫu cho yêu cầu thay đổi cần quản lý duyệt. approve()/reject() cố định quy trình; lớp con định nghĩa
 * cách áp dụng và xử lý khi bị từ chối.
 */
public abstract class ChangeRequest extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Nhân viên lập yêu cầu.
  private final Staff requester;
  // Thời điểm tạo đối tượng.
  private final Instant createdAt = Instant.now();
  // Trạng thái hiện tại của đối tượng.
  private RequestStatus status = RequestStatus.PENDING;
  // Quản lý xử lý yêu cầu.
  private Manager reviewer;
  // Ghi chú hoặc lý do xử lý.
  private String note;

  /**
   * Gắn nhân viên lập yêu cầu hợp lệ; trạng thái ban đầu là chờ duyệt.
   */
  protected ChangeRequest(Staff requester) {
    super();
    this.requester = Guard.notNull(requester, "Nhân viên");
  }

  /**
   * Để lớp con xác định sản phẩm chịu tác động của yêu cầu.
   */
  public abstract Product getProduct();

  /**
   * Để lớp con mô tả nội dung thay đổi cho người duyệt.
   */
  public abstract String getDescription();

  /**
   * Điểm mở rộng để lớp con áp dụng thay đổi sau khi kiểm tra trạng thái chờ duyệt.
   */
  protected abstract void apply();

  /**
   * Điểm mở rộng khi bị từ chối; mặc định không thực hiện thêm thao tác.
   */
  protected void onRejected() {}

  /**
   * Chỉ duyệt yêu cầu đang chờ; áp dụng thay đổi trước khi ghi trạng thái và người duyệt.
   */
  public final void approve(Manager manager) {
    Guard.notNull(manager, "Quản lý");
    checkPending();
    apply();
    finish(RequestStatus.APPROVED, manager, null);
  }

  /**
   * Chỉ từ chối yêu cầu đang chờ, bắt buộc có lý do và gọi xử lý bổ sung của lớp con.
   */
  public final void reject(Manager manager, String reason) {
    Guard.notNull(manager, "Quản lý");
    checkPending();
    String validReason = Guard.notBlank(reason, "Lý do từ chối");
    onRejected();
    finish(RequestStatus.REJECTED, manager, validReason);
  }

  /**
   * Kiểm tra yêu cầu còn đang chờ xử lý.
   */
  public boolean isPending() {
    return status == RequestStatus.PENDING;
  }

  /**
   * Ngăn duyệt hoặc từ chối lại yêu cầu đã xử lý.
   */
  private void checkPending() {
    if (!isPending()) {
      throw new BusinessRuleException("Yêu cầu này đã được xử lý");
    }
  }

  /**
   * Ghi trạng thái cuối, người duyệt và ghi chú của quyết định.
   */
  private void finish(RequestStatus newStatus, Manager manager, String note) {
    this.status = newStatus;
    this.reviewer = manager;
    this.note = note;
  }

  /**
   * Trả nhân viên lập yêu cầu.
   */
  public Staff getRequester() {
    return requester;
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
   * Trả quản lý xử lý yêu cầu.
   */
  public Manager getReviewer() {
    return reviewer;
  }

  /**
   * Trả ghi chú xử lý.
   */
  public String getNote() {
    return note;
  }

  /**
   * Trả chuỗi mô tả đối tượng để hiển thị.
   */
  @Override
  public String toString() {
    return getDescription();
  }
}

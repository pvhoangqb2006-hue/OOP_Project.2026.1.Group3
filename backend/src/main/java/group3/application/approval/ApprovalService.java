package group3.application.approval;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Manager;
import group3.domain.approval.ChangeRequest;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductChangeRequest;
import group3.shared.exception.ConflictException;
import java.util.List;

/**
 * Dịch vụ để quản lý xem, duyệt hoặc từ chối yêu cầu thay đổi; lưu đồng thời yêu cầu và sản phẩm trong giao
 * dịch.
 */
public final class ApprovalService {
  // Repository lưu yêu cầu thay đổi cần phê duyệt.
  private final Repository<ChangeRequest> requests;
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  private final Repository<Category> categories;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ApprovalService(
      Repository<ChangeRequest> requests,
      Repository<Product> products,
      Repository<Category> categories,
      UnitOfWork tx,
      AccessPolicy access) {
    this.requests = requests;
    this.products = products;
    this.categories = categories;
    this.tx = tx;
    this.access = access;
  }

  /**
   * Cho quản lý lấy danh sách yêu cầu còn chờ duyệt.
   */
  public List<ChangeRequest> pending() {
    return tx.read(
        () -> {
          access.manager();
          return requests.findAll().stream().filter(ChangeRequest::isPending).toList();
        });
  }

  /**
   * Duyệt, áp dụng thay đổi rồi lưu yêu cầu và sản phẩm trong cùng giao dịch.
   */
  public void approve(String id) {
    tx.run(
        () -> {
          Manager manager = access.manager();
          ChangeRequest request = requests.getById(id);
          if (request.isPending()
              && request instanceof ProductChangeRequest change
              && change.getAction() == ProductChangeRequest.Action.UPDATE
              && categories.findById(change.getNewCategory().getId()).isEmpty()) {
            throw new ConflictException("CATEGORY_CHANGED");
          }
          request.approve(manager);
          requests.save(request);
          products.save(request.getProduct());
        });
  }

  /**
   * Từ chối kèm lý do rồi lưu yêu cầu và trạng thái sản phẩm liên quan.
   */
  public void reject(String id, String reason) {
    tx.run(
        () -> {
          Manager manager = access.manager();
          ChangeRequest request = requests.getById(id);
          request.reject(manager, reason);
          requests.save(request);
          products.save(request.getProduct());
        });
  }
}

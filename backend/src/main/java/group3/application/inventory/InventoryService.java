package group3.application.inventory;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.approval.ChangeRequest;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductVariant;
import group3.domain.catalog.StockChangeRequest;
import java.util.List;

/**
 * Dịch vụ nhân viên xem kho và lập yêu cầu cập nhật tồn hoặc nhập thêm hàng để quản lý duyệt.
 */
public final class InventoryService {
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Repository lưu yêu cầu thay đổi cần phê duyệt.
  private final Repository<ChangeRequest> requests;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public InventoryService(
      Repository<Product> products,
      Repository<ChangeRequest> requests,
      UnitOfWork tx,
      AccessPolicy access) {
    this.products = products;
    this.requests = requests;
    this.tx = tx;
    this.access = access;
  }

  /**
   * Cho nhân viên xem các biến thể của sản phẩm đang bán.
   */
  public List<ProductVariant> manageStorage() {
    return tx.read(
        () -> {
          access.staff();
          return products.findAll().stream()
              .filter(Product::isOnSale)
              .flatMap(p -> p.getVariants().stream())
              .toList();
        });
  }

  /**
   * Lập yêu cầu đặt tồn kho của một biến thể về số lượng mới.
   */
  public StockChangeRequest updateStock(String productId, String variantId, int quantity) {
    return tx.write(
        () -> {
          StockChangeRequest request =
              StockChangeRequest.updateStock(
                  access.staff(), products.getById(productId).getVariant(variantId), quantity);
          requests.insert(request);
          return request;
        });
  }

  /**
   * Lập yêu cầu nhập thêm biến thể từ nhà cung cấp để quản lý duyệt.
   */
  public StockChangeRequest requestProducts(
      String productId, String variantId, int quantity, String supplier) {
    return tx.write(
        () -> {
          StockChangeRequest request =
              StockChangeRequest.requestProducts(
                  access.staff(),
                  products.getById(productId).getVariant(variantId),
                  quantity,
                  supplier);
          requests.insert(request);
          return request;
        });
  }
}

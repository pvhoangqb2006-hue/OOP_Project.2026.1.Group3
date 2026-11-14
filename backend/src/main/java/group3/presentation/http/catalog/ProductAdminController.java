package group3.presentation.http.catalog;

import group3.application.catalog.CatalogService;
import group3.application.catalog.ProductManagementService;
import group3.presentation.contract.approval.ChangeRequestResponse;
import group3.presentation.contract.catalog.AdminProductResponse;
import group3.presentation.contract.catalog.CategoryRequest;
import group3.presentation.contract.catalog.CategoryResponse;
import group3.presentation.contract.catalog.ChangePriceRequest;
import group3.presentation.contract.catalog.CreateProductRequest;
import group3.presentation.contract.catalog.ProductImageRequest;
import group3.presentation.contract.catalog.UpdateProductRequest;
import group3.presentation.contract.common.PageResponse;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.math.BigDecimal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API cho nhân viên quản lý sản phẩm, giá, ảnh và danh mục. Thêm/sửa/gỡ sản phẩm và đổi giá chỉ tạo yêu
 * cầu chờ quản lý duyệt nên trả HTTP 202 kèm yêu cầu vừa tạo.
 */
@RestController
@RequestMapping("/api/v1/admin")
public final class ProductAdminController {
  // Dịch vụ quản lý sản phẩm, ảnh, danh mục và yêu cầu thay đổi.
  private final ProductManagementService management;
  // Dịch vụ tra cứu catalog, dùng để xem sản phẩm ở mọi trạng thái.
  private final CatalogService catalog;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ProductAdminController(ProductManagementService management, CatalogService catalog) {
    this.management = management;
    this.catalog = catalog;
  }

  /**
   * Trả mọi sản phẩm, kể cả chờ duyệt, bị từ chối hoặc đã gỡ.
   */
  @GetMapping("/products")
  public PageResponse<AdminProductResponse> products() {
    return new PageResponse<>(
        catalog.browseAllProducts().stream().map(AdminProductResponse::of).toList(), null);
  }

  /**
   * Tạo sản phẩm chờ duyệt cùng yêu cầu thêm mới.
   */
  @PostMapping("/products")
  public ResponseEntity<ChangeRequestResponse> add(@RequestBody CreateProductRequest input) {
    return ResponseEntity.accepted()
        .body(
            ChangeRequestResponse.of(
                management.addProduct(
                    input.name(),
                    input.description(),
                    input.brand(),
                    input.categoryId(),
                    money(input.price()),
                    input.sizes(),
                    input.colors(),
                    input.stockPerVariant())));
  }

  /**
   * Tạo yêu cầu sửa thông tin sản phẩm đang bán.
   */
  @PatchMapping("/products/{id}")
  public ResponseEntity<ChangeRequestResponse> update(
      @PathVariable String id, @RequestBody UpdateProductRequest input) {
    return ResponseEntity.accepted()
        .body(
            ChangeRequestResponse.of(
                management.updateProduct(
                    id, input.name(), input.description(), input.brand(), input.categoryId())));
  }

  /**
   * Tạo yêu cầu gỡ sản phẩm đang bán.
   */
  @DeleteMapping("/products/{id}")
  public ResponseEntity<ChangeRequestResponse> remove(@PathVariable String id) {
    return ResponseEntity.accepted().body(ChangeRequestResponse.of(management.removeProduct(id)));
  }

  /**
   * Tạo yêu cầu đổi giá sản phẩm.
   */
  @PostMapping("/products/{id}/price-change-requests")
  public ResponseEntity<ChangeRequestResponse> changePrice(
      @PathVariable String id, @RequestBody ChangePriceRequest input) {
    return ResponseEntity.accepted()
        .body(ChangeRequestResponse.of(management.managePrice(id, money(input.newPrice()))));
  }

  /**
   * Thêm ảnh vào sản phẩm.
   */
  @PostMapping("/products/{id}/images")
  public ResponseEntity<Void> addImage(
      @PathVariable String id, @RequestBody ProductImageRequest input) {
    management.addProductImage(id, input.url());
    return ResponseEntity.noContent().build();
  }

  /**
   * Xóa ảnh khỏi sản phẩm; URL ảnh gửi qua tham số truy vấn.
   */
  @DeleteMapping("/products/{id}/images")
  public ResponseEntity<Void> removeImage(@PathVariable String id, @RequestParam String url) {
    management.removeProductImage(id, url);
    return ResponseEntity.noContent().build();
  }

  /**
   * Tạo danh mục và trả HTTP 201.
   */
  @PostMapping("/categories")
  public ResponseEntity<CategoryResponse> addCategory(@RequestBody CategoryRequest input) {
    return ResponseEntity.status(201)
        .body(CategoryResponse.of(management.addCategory(input.name())));
  }

  /**
   * Đổi tên danh mục.
   */
  @PatchMapping("/categories/{id}")
  public ResponseEntity<Void> renameCategory(
      @PathVariable String id, @RequestBody CategoryRequest input) {
    management.renameCategory(id, input.name());
    return ResponseEntity.noContent().build();
  }

  /**
   * Xóa danh mục chưa có sản phẩm.
   */
  @DeleteMapping("/categories/{id}")
  public ResponseEntity<Void> deleteCategory(@PathVariable String id) {
    management.deleteCategory(id);
    return ResponseEntity.noContent().build();
  }

  /**
   * Chuyển số tiền VND bắt buộc sang Money.
   */
  private static Money money(BigDecimal amount) {
    return new Money(Guard.notNull(amount, "Giá"), "VND");
  }
}

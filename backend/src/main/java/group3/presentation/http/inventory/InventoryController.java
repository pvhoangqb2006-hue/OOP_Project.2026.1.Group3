package group3.presentation.http.inventory;

import group3.application.inventory.InventoryService;
import group3.presentation.contract.approval.ChangeRequestResponse;
import group3.presentation.contract.common.PageResponse;
import group3.presentation.contract.inventory.InventoryItemResponse;
import group3.presentation.contract.inventory.RestockRequest;
import group3.presentation.contract.inventory.StockUpdateRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API kho cho nhân viên: xem tồn của các SKU đang bán, đề xuất đặt lại tồn hoặc nhập thêm hàng. Các đề
 * xuất chờ quản lý duyệt nên trả HTTP 202.
 */
@RestController
@RequestMapping("/api/v1/admin/inventory")
public final class InventoryController {
  // Dịch vụ xem kho và lập yêu cầu thay đổi kho.
  private final InventoryService inventory;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public InventoryController(InventoryService inventory) {
    this.inventory = inventory;
  }

  /**
   * Trả tồn kho của các SKU thuộc sản phẩm đang bán.
   */
  @GetMapping
  public PageResponse<InventoryItemResponse> storage() {
    return new PageResponse<>(
        inventory.manageStorage().stream().map(InventoryItemResponse::of).toList(), null);
  }

  /**
   * Đề xuất đặt lại số tồn của một SKU.
   */
  @PostMapping("/{articleId}/skus/{skuId}/stock-updates")
  public ResponseEntity<ChangeRequestResponse> updateStock(
      @PathVariable String articleId,
      @PathVariable String skuId,
      @RequestBody StockUpdateRequest input) {
    return ResponseEntity.accepted()
        .body(
            ChangeRequestResponse.of(inventory.updateStock(articleId, skuId, input.quantity())));
  }

  /**
   * Đề xuất nhập thêm hàng cho một SKU từ nhà cung cấp.
   */
  @PostMapping("/{articleId}/skus/{skuId}/restock-requests")
  public ResponseEntity<ChangeRequestResponse> restock(
      @PathVariable String articleId,
      @PathVariable String skuId,
      @RequestBody RestockRequest input) {
    return ResponseEntity.accepted()
        .body(
            ChangeRequestResponse.of(
                inventory.requestProducts(articleId, skuId, input.quantity(), input.supplier())));
  }
}

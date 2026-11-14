package group3.presentation.http.commerce;

import group3.application.order.OrderService;
import group3.application.order.PaymentReconciliationService;
import group3.domain.order.OrderStatus;
import group3.presentation.contract.common.PageResponse;
import group3.presentation.contract.order.OrderResponse;
import group3.presentation.contract.order.ReconciliationResponse;
import group3.presentation.contract.order.ShipmentResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API vận hành đơn hàng cho nhân viên: xem mọi đơn, tạo vận đơn, xác nhận đã giao; quản lý có thể chạy
 * đối soát thanh toán ngay.
 */
@RestController
@RequestMapping("/api/v1/admin")
public final class OrderAdminController {
  // Dịch vụ đặt hàng, giao hàng và tra cứu đơn.
  private final OrderService orders;
  // Dịch vụ đối soát thanh toán/hoàn tiền chưa rõ kết quả.
  private final PaymentReconciliationService reconciliation;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public OrderAdminController(
      OrderService orders, PaymentReconciliationService reconciliation) {
    this.orders = orders;
    this.reconciliation = reconciliation;
  }

  /**
   * Trả một trang đơn hàng mới nhất trước, có thể lọc theo trạng thái.
   */
  @GetMapping("/orders")
  public PageResponse<OrderResponse> orders(
      @RequestParam(defaultValue = "20") int limit,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false) OrderStatus status) {
    var page = orders.viewAllOrders(cursor, limit, status);
    return new PageResponse<>(
        page.items().stream().map(OrderResponse::of).toList(), page.nextCursor());
  }

  /**
   * Tạo vận đơn cho đơn đã xác nhận và trả HTTP 201.
   */
  @PostMapping("/orders/{id}/shipments")
  public ResponseEntity<ShipmentResponse> ship(@PathVariable String id) {
    return ResponseEntity.status(201).body(ShipmentResponse.of(orders.createShipment(id)));
  }

  /**
   * Xác nhận đơn đang giao đã giao thành công.
   */
  @PostMapping("/orders/{id}/delivery")
  public ResponseEntity<Void> deliver(@PathVariable String id) {
    orders.updateOrderStatus(id, OrderStatus.DELIVERED);
    return ResponseEntity.noContent().build();
  }

  /**
   * Cho quản lý chạy đối soát ngay và trả số đơn theo từng kết quả.
   */
  @PostMapping("/payments/reconciliation")
  public ReconciliationResponse reconcile() {
    return ReconciliationResponse.of(reconciliation.reconcileNow());
  }
}

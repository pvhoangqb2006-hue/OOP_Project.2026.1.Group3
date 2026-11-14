package group3.presentation.contract.report;

import group3.application.report.SalesReport;
import group3.presentation.contract.common.MoneyResponse;
import group3.presentation.contract.inventory.InventoryItemResponse;
import java.time.LocalDate;
import java.util.List;

/**
 * Dữ liệu báo cáo bán hàng theo khoảng ngày UTC.
 *
 * @param from Ngày đầu, bao gồm.
 * @param to Ngày cuối, bao gồm.
 * @param totalOrders Tổng số đơn.
 * @param deliveredOrders Số đơn đã giao.
 * @param cancelledOrders Số đơn đã hủy.
 * @param revenue Doanh thu của đơn đã trả tiền.
 * @param refundedAmount Tổng tiền đã hoàn.
 * @param bestSellers Tối đa 5 sản phẩm bán chạy.
 * @param lowStock Các SKU đang bán có tồn không quá 5.
 */
public record SalesReportResponse(
    LocalDate from,
    LocalDate to,
    int totalOrders,
    int deliveredOrders,
    int cancelledOrders,
    MoneyResponse revenue,
    MoneyResponse refundedAmount,
    List<BestSeller> bestSellers,
    List<InventoryItemResponse> lowStock) {

  /**
   * Một sản phẩm bán chạy.
   *
   * @param articleId ID sản phẩm.
   * @param title Tên sản phẩm.
   * @param quantity Số lượng đã bán.
   */
  public record BestSeller(String articleId, String title, int quantity) {}

  /**
   * Ánh xạ báo cáo nghiệp vụ.
   */
  public static SalesReportResponse of(SalesReport r) {
    return new SalesReportResponse(
        r.from(),
        r.to(),
        r.totalOrders(),
        r.deliveredOrders(),
        r.cancelledOrders(),
        MoneyResponse.of(r.revenue()),
        MoneyResponse.of(r.refundedAmount()),
        r.bestSellers().values().stream()
            .map(p -> new BestSeller(p.articleId(), p.title(), p.quantity()))
            .toList(),
        r.lowStockVariants().stream().map(InventoryItemResponse::of).toList());
  }
}

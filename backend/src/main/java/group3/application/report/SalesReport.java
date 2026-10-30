package group3.application.report;

import group3.domain.catalog.ProductVariant;
import group3.shared.money.Money;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dữ liệu báo cáo bán hàng bất biến; sao chép các tập hợp để bên nhận không sửa được nội dung danh sách và
 * bảng tổng hợp.
 *
 * @param from Ngày đầu khoảng báo cáo, bao gồm ngày này.
 * @param to Ngày cuối khoảng báo cáo, bao gồm ngày này.
 * @param totalOrders Tổng số đơn được tạo trong khoảng ngày.
 * @param deliveredOrders Số đơn đang ở trạng thái đã giao.
 * @param cancelledOrders Số đơn đã hủy.
 * @param revenue Tổng tiền đơn đã trả, không gồm đơn hủy/hoàn.
 * @param refundedAmount Tổng tiền của các đơn đã hoàn.
 * @param bestSellers Tối đa 5 sản phẩm có số lượng bán cao nhất.
 * @param lowStockVariants Các biến thể đang bán có tồn kho hiện tại không quá 5.
 */
public record SalesReport(
    LocalDate from,
    LocalDate to,
    int totalOrders,
    int deliveredOrders,
    int cancelledOrders,
    Money revenue,
    Money refundedAmount,
    Map<String, ProductSales> bestSellers,
    List<ProductVariant> lowStockVariants) {
  /**
   * Tổng số lượng bán của một sản phẩm trong khoảng báo cáo.
   *
   * @param articleId ID sản phẩm.
   * @param title Tên sản phẩm.
   * @param quantity Số lượng của dòng hoặc số lượng đã bán.
   */
  public record ProductSales(String articleId, String title, int quantity) {}

  /**
   * Sao chép bảng bán chạy và danh sách tồn thấp, ngăn bên ngoài sửa các tập hợp của báo cáo.
   */
  public SalesReport {
    bestSellers = Collections.unmodifiableMap(new LinkedHashMap<>(bestSellers));
    lowStockVariants = List.copyOf(lowStockVariants);
  }
}

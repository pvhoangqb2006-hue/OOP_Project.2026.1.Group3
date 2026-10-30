package group3.application.report;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductVariant;
import group3.domain.order.Order;
import group3.domain.order.OrderItem;
import group3.domain.order.OrderStatus;
import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tạo báo cáo theo khoảng ngày UTC cho quản lý: số đơn, doanh thu đã thanh toán, tiền hoàn, sản phẩm bán chạy
 * và biến thể sắp hết hàng.
 */
public final class ReportService {
  // Repository lưu đơn hàng dùng để lập báo cáo.
  private final Repository<Order> orders;
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ReportService(
      Repository<Order> orders, Repository<Product> products, UnitOfWork tx, AccessPolicy access) {
    this.orders = orders;
    this.products = products;
    this.tx = tx;
    this.access = access;
  }

  /**
   * Chọn đơn theo ngày tạo UTC trong khoảng bao gồm hai đầu; tổng hợp doanh thu, hoàn tiền, top 5 và biến thể
   * tồn không quá 5.
   */
  public SalesReport viewReport(LocalDate from, LocalDate to) {
    return tx.read(
        () -> {
          access.manager();
          Guard.notNull(from, "From");
          Guard.notNull(to, "To");
          if (to.isBefore(from)) throw new ValidationException("INVALID_DATE_RANGE");
          List<Order> selected =
              orders.findAll().stream()
                  .filter(
                      o -> {
                        LocalDate d = o.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
                        return !d.isBefore(from) && !d.isAfter(to);
                      })
                  .toList();
          Money revenue = Money.ZERO, refunded = Money.ZERO;
          Map<String, SalesReport.ProductSales> sold = new HashMap<>();
          // Tách tiền đã hoàn; chỉ cộng doanh thu và số bán cho đơn đã trả tiền, chưa hủy/hoàn.
          for (Order order : selected) {
            if (order.getStatus() == OrderStatus.REFUNDED) {
              refunded = refunded.plus(order.getTotal());
              continue;
            }
            if (!order.getPayment().isPaid() || order.getStatus() == OrderStatus.CANCELLED)
              continue;
            revenue = revenue.plus(order.getTotal());
            for (OrderItem line : order.getItems()) {
              String id = line.getVariant().getProduct().getId();
              SalesReport.ProductSales old = sold.get(id);
              sold.put(
                  id,
                  new SalesReport.ProductSales(
                      id,
                      line.getProductName(),
                      line.getQuantity() + (old == null ? 0 : old.quantity())));
            }
          }
          // Xếp top 5 theo số lượng giảm dần, dùng ID làm tiêu chí phụ khi bằng nhau.
          Map<String, SalesReport.ProductSales> best = new LinkedHashMap<>();
          sold.values().stream()
              .sorted(
                  Comparator.comparingInt(SalesReport.ProductSales::quantity)
                      .reversed()
                      .thenComparing(SalesReport.ProductSales::articleId))
              .limit(5)
              .forEach(p -> best.put(p.articleId(), p));
          // Tồn thấp là ảnh chụp kho hiện tại, không giới hạn theo khoảng ngày báo cáo.
          List<ProductVariant> low =
              products.findAll().stream()
                  .filter(Product::isOnSale)
                  .flatMap(p -> p.getVariants().stream())
                  .filter(v -> v.getStock() <= 5)
                  .toList();
          return new SalesReport(
              from,
              to,
              selected.size(),
              (int) selected.stream().filter(o -> o.getStatus() == OrderStatus.DELIVERED).count(),
              (int) selected.stream().filter(o -> o.getStatus() == OrderStatus.CANCELLED).count(),
              revenue,
              refunded,
              best,
              low);
        });
  }
}

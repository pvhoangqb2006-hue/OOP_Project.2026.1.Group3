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
import java.time.*;
import java.util.*;

public final class ReportService {
  private final Repository<Order> orders;
  private final Repository<Product> products;
  private final UnitOfWork tx;
  private final AccessPolicy access;

  public ReportService(
      Repository<Order> orders, Repository<Product> products, UnitOfWork tx, AccessPolicy access) {
    this.orders = orders;
    this.products = products;
    this.tx = tx;
    this.access = access;
  }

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
          Map<String, SalesReport.ProductSales> best = new LinkedHashMap<>();
          sold.values().stream()
              .sorted(
                  Comparator.comparingInt(SalesReport.ProductSales::quantity)
                      .reversed()
                      .thenComparing(SalesReport.ProductSales::articleId))
              .limit(5)
              .forEach(p -> best.put(p.articleId(), p));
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

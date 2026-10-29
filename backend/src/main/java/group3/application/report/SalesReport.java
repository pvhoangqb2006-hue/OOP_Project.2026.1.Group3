package group3.application.report;

import group3.domain.catalog.ProductVariant;
import group3.shared.money.Money;
import java.time.LocalDate;
import java.util.*;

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
  public record ProductSales(String articleId, String title, int quantity) {}

  public SalesReport {
    bestSellers = Collections.unmodifiableMap(new LinkedHashMap<>(bestSellers));
    lowStockVariants = List.copyOf(lowStockVariants);
  }
}

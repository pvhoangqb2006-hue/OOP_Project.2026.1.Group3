package group3.infrastructure.persistence.postgres;

import group3.domain.common.BaseEntity;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

/** Maintains the delivered-purchase projection in the same transaction as the source snapshot. */
final class PostgresRecommendationPurchases {
  private PostgresRecommendationPurchases() {}

  private static boolean delivered(Order order) {
    return order.getStatus() == OrderStatus.DELIVERED && order.getPayment().isPaid();
  }

  static Set<String> deliveredIds(Collection<BaseEntity> entities) {
    var ids = new HashSet<String>();
    for (BaseEntity entity : entities) if (delivered((Order) entity)) ids.add(entity.getId());
    return ids;
  }

  static void synchronize(Connection connection, Collection<BaseEntity> entities, Set<String> previous) {
    var delivered = new HashMap<String, Order>();
    for (BaseEntity entity : entities) {
      Order order = (Order) entity;
      if (delivered(order)) delivered.put(order.getId(), order);
    }
    if (previous != null && previous.equals(delivered.keySet())) return;
    try {
      Set<String> existing = previous == null ? new HashSet<>() : previous;
      if (previous == null) try (var query = connection.prepareStatement("SELECT DISTINCT order_id FROM public.backend_recommendation_purchases");
           var rows = query.executeQuery()) {
        while (rows.next()) existing.add(rows.getString(1));
      }
      try (var delete = connection.prepareStatement("DELETE FROM public.backend_recommendation_purchases WHERE order_id=?")) {
        for (String id : existing) if (!delivered.containsKey(id)) { delete.setString(1,id); delete.addBatch(); }
        delete.executeBatch();
      }
      try (var insert = connection.prepareStatement("INSERT INTO public.backend_recommendation_purchases(order_id,customer_id,product_id,placed_at) VALUES(?,?,?,?) ON CONFLICT DO NOTHING")) {
        for (Order order : delivered.values()) {
          if (existing.contains(order.getId())) continue;
          var articles = new HashSet<String>();
          for (var item : order.getItems()) articles.add(item.getVariant().getProduct().getId());
          for (String article : articles) {
            insert.setString(1,order.getId()); insert.setString(2,order.getCustomer().getId());
            insert.setString(3,article); insert.setObject(4,order.getCreatedAt().atOffset(ZoneOffset.UTC));
            insert.addBatch();
          }
        }
        insert.executeBatch();
      }
    } catch (SQLException e) { throw new IllegalStateException("Cannot synchronize recommendation purchases",e); }
  }
}

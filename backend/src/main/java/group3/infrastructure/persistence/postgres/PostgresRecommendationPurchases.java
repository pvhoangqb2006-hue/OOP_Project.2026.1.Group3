package group3.infrastructure.persistence.postgres;

import group3.domain.common.BaseEntity;
import group3.domain.order.Order;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/** Maintains confirmed purchase history and settled-sale flags alongside the source orders. */
final class PostgresRecommendationPurchases {
  private PostgresRecommendationPurchases() {}

  static Map<String, Boolean> purchaseStates(Collection<BaseEntity> entities) {
    var states = new HashMap<String, Boolean>();
    for (BaseEntity entity : entities) {
      Order order = (Order) entity;
      if (order.isConfirmedPurchase()) states.put(order.getId(), order.isSettledPurchase());
    }
    return states;
  }

  static void synchronize(Connection connection, Collection<BaseEntity> entities, Map<String, Boolean> previous) {
    Map<String, Boolean> current = purchaseStates(entities);
    if (previous != null && previous.equals(current)) return;
    try {
      Map<String, Boolean> existing = previous == null ? new HashMap<>() : previous;
      if (previous == null) try (var query = connection.prepareStatement(
          "SELECT DISTINCT order_id, settled FROM public.backend_recommendation_purchases");
          var rows = query.executeQuery()) {
        while (rows.next()) existing.put(rows.getString(1), rows.getBoolean(2));
      }
      try (var delete = connection.prepareStatement(
          "DELETE FROM public.backend_recommendation_purchases WHERE order_id=?")) {
        for (String id : existing.keySet()) if (!current.containsKey(id)) {
          delete.setString(1, id);
          delete.addBatch();
        }
        delete.executeBatch();
      }
      try (var insert = connection.prepareStatement("""
          INSERT INTO public.backend_recommendation_purchases(order_id,customer_id,product_id,placed_at,settled)
          VALUES(?,?,?,?,?) ON CONFLICT (order_id,product_id) DO UPDATE SET settled=EXCLUDED.settled
          """)) {
        for (BaseEntity entity : entities) {
          Order order = (Order) entity;
          Boolean settled = current.get(order.getId());
          if (settled == null || settled.equals(existing.get(order.getId()))) continue;
          var articles = new HashSet<String>();
          for (var item : order.getItems()) articles.add(item.getVariant().getProduct().getId());
          for (String article : articles) {
            insert.setString(1, order.getId());
            insert.setString(2, order.getCustomer().getId());
            insert.setString(3, article);
            insert.setObject(4, order.getCreatedAt().atOffset(ZoneOffset.UTC));
            insert.setBoolean(5, settled);
            insert.addBatch();
          }
        }
        insert.executeBatch();
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Cannot synchronize recommendation purchases", e);
    }
  }
}

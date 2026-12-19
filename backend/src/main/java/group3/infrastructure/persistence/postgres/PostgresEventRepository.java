package group3.infrastructure.persistence.postgres;

import group3.application.port.persistence.Repository;
import group3.application.port.recommendation.RecommendationSignalReader;
import group3.application.port.recommendation.RecommendationContext.Interaction;
import group3.domain.tracking.EventType;
import group3.domain.tracking.InteractionEvent;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.Instant;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;

public final class PostgresEventRepository implements Repository<InteractionEvent>, RecommendationSignalReader {
  private static final String SELECT = """
      SELECT event_id, owner_key, event_type, product_id, recommendation_request_id, dwell_ms,
             occurred_at, received_at, from_backend, fingerprint
      FROM public.backend_interaction_events
      """;
  private final PostgresUnitOfWork tx;

  public PostgresEventRepository(PostgresUnitOfWork tx) {
    this.tx = tx;
  }

  @Override
  public void insert(InteractionEvent event) {
    String sql = """
        INSERT INTO public.backend_interaction_events
          (owner_key, event_type, product_id, recommendation_request_id, dwell_ms, occurred_at,
           received_at, from_backend, fingerprint, event_id)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT (event_id) DO NOTHING
        """;
    if (write(sql, event) == 0) throw new ConflictException("DUPLICATE_ID");
  }

  @Override
  public void save(InteractionEvent event) {
    String sql = """
        UPDATE public.backend_interaction_events
        SET owner_key = ?, event_type = ?, product_id = ?, recommendation_request_id = ?,
            dwell_ms = ?, occurred_at = ?, received_at = ?, from_backend = ?, fingerprint = ?
        WHERE event_id = ?
        """;
    if (write(sql, event) == 0) throw new NotFoundException("RESOURCE_NOT_FOUND");
  }

  private int write(String sql, InteractionEvent event) {
    try (var statement = tx.connection(true).prepareStatement(sql)) {
      statement.setString(1, event.getOwnerKey());
      statement.setString(2, event.getType().name());
      statement.setString(3, event.getProductId());
      statement.setString(4, event.getRecommendationRequestId());
      statement.setObject(5, event.getDwellMillis());
      statement.setObject(6, event.getOccurredAt().atOffset(ZoneOffset.UTC));
      statement.setObject(7, event.getReceivedAt().atOffset(ZoneOffset.UTC));
      statement.setBoolean(8, event.isFromBackend());
      statement.setString(9, event.getFingerprint());
      statement.setString(10, event.getId());
      return statement.executeUpdate();
    } catch (SQLException failure) {
      throw failure(failure);
    }
  }

  @Override
  public Optional<InteractionEvent> findById(String id) {
    try (var statement = tx.connection(false).prepareStatement(SELECT + "WHERE event_id = ?")) {
      statement.setString(1, id);
      try (var rows = statement.executeQuery()) {
        return rows.next() ? Optional.of(read(rows)) : Optional.empty();
      }
    } catch (SQLException failure) {
      throw failure(failure);
    }
  }

  @Override
  public List<InteractionEvent> findAll() {
    try (var statement = tx.connection(false).prepareStatement(SELECT);
        var rows = statement.executeQuery()) {
      var events = new ArrayList<InteractionEvent>();
      while (rows.next()) events.add(read(rows));
      return events;
    } catch (SQLException failure) {
      throw failure(failure);
    }
  }

  @Override public List<Purchase> purchases(String customerId, Instant now) {
    if (customerId == null) return List.of();
    String sql = "SELECT product_id,placed_at FROM public.backend_recommendation_purchases WHERE customer_id=? AND placed_at<=?";
    try (var statement = tx.connection(false).prepareStatement(sql)) {
      statement.setString(1,customerId); statement.setObject(2,now.atOffset(ZoneOffset.UTC));
      try (var rows = statement.executeQuery()) {
        List<Purchase> result = new ArrayList<>();
        while (rows.next()) result.add(new Purchase(rows.getString(1),rows.getObject(2,OffsetDateTime.class).toInstant()));
        return result;
      }
    } catch (SQLException e) { throw failure(e); }
  }

  @Override public Map<String,Integer> recentSales(Instant from, Instant now) {
    return counts("""
        SELECT product_id,count(*) FROM (SELECT DISTINCT customer_id,product_id,
            (placed_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
          FROM public.backend_recommendation_purchases WHERE settled AND placed_at BETWEEN ? AND ?) purchases GROUP BY product_id
        """, from, now);
  }

  @Override public Activity recentActivity(Set<String> owners, Instant from, Instant now) {
    Map<String,Integer> totals = counts("""
        SELECT product_id,SUM(CASE event_type WHEN 'VIEW' THEN 1 WHEN 'CLICK' THEN 2 WHEN 'FAVORITE' THEN 3 ELSE 4 END)
        FROM (SELECT DISTINCT owner_key,product_id,event_type,(occurred_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
          FROM public.backend_interaction_events WHERE occurred_at BETWEEN ? AND ?
          AND event_type IN ('VIEW','CLICK','FAVORITE','ADD_TO_CART')) events GROUP BY product_id
        """,from,now);
    if (owners.isEmpty()) return new Activity(List.of(),totals);
    String sql = """
        SELECT product_id,event_type,(occurred_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS day
        FROM public.backend_interaction_events WHERE owner_key = ANY (?) AND occurred_at BETWEEN ? AND ?
        AND event_type IN ('VIEW','CLICK','FAVORITE','ADD_TO_CART')
        GROUP BY product_id,event_type,day ORDER BY max(occurred_at) DESC,product_id,
          CASE event_type WHEN 'CLICK' THEN 1 WHEN 'VIEW' THEN 2 WHEN 'FAVORITE' THEN 3 ELSE 4 END LIMIT 80
        """;
    var connection = tx.connection(false);
    try (var statement = connection.prepareStatement(sql)) {
      var ownerKeys = connection.createArrayOf("text", owners.toArray(String[]::new));
      try {
        statement.setArray(1, ownerKeys);
        statement.setObject(2, now.minus(Duration.ofDays(30)).atOffset(ZoneOffset.UTC));
        statement.setObject(3, now.atOffset(ZoneOffset.UTC));
        try (var rows = statement.executeQuery()) {
          var history = new ArrayList<Interaction>();
          while (rows.next()) history.add(new Interaction(rows.getString(1), rows.getObject(3, LocalDate.class), rows.getString(2)));
          return new Activity(history, totals);
        }
      } finally {
        ownerKeys.free();
      }
    } catch (SQLException e) { throw failure(e); }
  }

  @Override public Map<String,Integer> boughtTogether(String anchorId) {
    return counts("""
        SELECT other.product_id,count(*) FROM public.backend_recommendation_purchases anchor
        JOIN public.backend_recommendation_purchases other USING(order_id)
        WHERE anchor.settled AND other.settled AND anchor.product_id=?
          AND other.product_id<>anchor.product_id GROUP BY other.product_id
        """,anchorId);
  }

  private Map<String,Integer> counts(String query, Object... args) {
    try (var statement = tx.connection(false).prepareStatement(query)) {
      for (int i=0;i<args.length;i++) statement.setObject(i+1,args[i] instanceof Instant instant ? instant.atOffset(ZoneOffset.UTC) : args[i]);
      try (var rows = statement.executeQuery()) {
        Map<String,Integer> result = new HashMap<>();
        while (rows.next()) result.put(rows.getString(1),(int)Math.min(Integer.MAX_VALUE,rows.getLong(2)));
        return result;
      }
    } catch (SQLException e) { throw failure(e); }
  }

  @Override
  public void delete(InteractionEvent event) {
    try (var statement = tx.connection(true).prepareStatement(
        "DELETE FROM public.backend_interaction_events WHERE event_id = ?")) {
      statement.setString(1, event.getId());
      statement.executeUpdate();
    } catch (SQLException failure) {
      throw failure(failure);
    }
  }

  private static InteractionEvent read(ResultSet row) throws SQLException {
    return new InteractionEvent(row.getString("event_id"), row.getString("owner_key"),
        EventType.valueOf(row.getString("event_type")), row.getString("product_id"),
        row.getString("recommendation_request_id"), row.getObject("dwell_ms", Long.class),
        row.getObject("occurred_at", OffsetDateTime.class).toInstant(),
        row.getObject("received_at", OffsetDateTime.class).toInstant(),
        row.getBoolean("from_backend"), row.getString("fingerprint"));
  }

  private static IllegalStateException failure(SQLException cause) {
    return new IllegalStateException("PostgreSQL interaction event transaction failed.", cause);
  }
}

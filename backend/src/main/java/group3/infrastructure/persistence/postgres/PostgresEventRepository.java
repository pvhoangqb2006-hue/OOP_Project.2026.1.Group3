package group3.infrastructure.persistence.postgres;

import group3.application.port.persistence.Repository;
import group3.domain.tracking.EventType;
import group3.domain.tracking.InteractionEvent;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class PostgresEventRepository implements Repository<InteractionEvent> {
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

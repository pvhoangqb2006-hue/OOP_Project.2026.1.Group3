package group3.infrastructure.persistence.postgres;

import group3.application.port.persistence.Repository;
import group3.domain.recommendation.RecommendationPlacement;
import group3.domain.recommendation.RecommendationRecord;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Durable recommendation requests, independent of the serialized store graph. */
public final class PostgresRecommendationRepository implements Repository<RecommendationRecord> {
  private static final String SELECT = "SELECT request_id,placement,owner_key,anchor_product_id,component_version,product_ids,fallback_reason,latency_millis,created_at FROM public.backend_recommendation_records";
  private final PostgresUnitOfWork tx;
  public PostgresRecommendationRepository(PostgresUnitOfWork tx) { this.tx = tx; }

  @Override public void insert(RecommendationRecord record) {
    if (write(record, false) == 0) throw new ConflictException("DUPLICATE_ID");
  }
  void backfill(RecommendationRecord record) { write(record, false); }
  @Override public void save(RecommendationRecord record) {
    if (write(record, true) == 0) throw new NotFoundException("RESOURCE_NOT_FOUND");
  }
  private int write(RecommendationRecord record, boolean update) {
    String sql = update ? "UPDATE public.backend_recommendation_records SET placement=?,owner_key=?,anchor_product_id=?,component_version=?,product_ids=?,fallback_reason=?,latency_millis=?,created_at=? WHERE request_id=?"
        : "INSERT INTO public.backend_recommendation_records(placement,owner_key,anchor_product_id,component_version,product_ids,fallback_reason,latency_millis,created_at,request_id) VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(request_id) DO NOTHING";
    var connection = tx.connection(true);
    try (var statement = connection.prepareStatement(sql)) {
      statement.setString(1, record.getPlacement().name());
      statement.setString(2, record.getOwnerKey());
      statement.setString(3, record.getAnchorProductId());
      statement.setString(4, record.getComponentVersion());
      var ids = connection.createArrayOf("text", record.getProductIds().toArray(String[]::new));
      try {
        statement.setArray(5, ids);
        statement.setString(6, record.getFallbackReason());
        statement.setLong(7, record.getLatencyMillis());
        statement.setObject(8, record.getCreatedAt().atOffset(ZoneOffset.UTC));
        statement.setString(9, record.getId());
        return statement.executeUpdate();
      } finally { ids.free(); }
    } catch (SQLException e) { throw failure(e); }
  }
  @Override public Optional<RecommendationRecord> findById(String id) {
    try (var statement = tx.connection(false).prepareStatement(SELECT + " WHERE request_id=?")) {
      statement.setString(1,id);
      try (var rows = statement.executeQuery()) { return rows.next() ? Optional.of(read(rows)) : Optional.empty(); }
    } catch (SQLException e) { throw failure(e); }
  }
  @Override public List<RecommendationRecord> findAll() {
    try (var statement = tx.connection(false).prepareStatement(SELECT); var rows = statement.executeQuery()) {
      List<RecommendationRecord> records = new ArrayList<>();
      while (rows.next()) records.add(read(rows));
      return records;
    } catch (SQLException e) { throw failure(e); }
  }
  @Override public void delete(RecommendationRecord record) {
    try (var statement = tx.connection(true).prepareStatement("DELETE FROM public.backend_recommendation_records WHERE request_id=?")) {
      statement.setString(1,record.getId()); statement.executeUpdate();
    } catch (SQLException e) { throw failure(e); }
  }
  private static RecommendationRecord read(ResultSet row) throws SQLException {
    var array = row.getArray("product_ids");
    try {
      return new RecommendationRecord(row.getString("request_id"), RecommendationPlacement.valueOf(row.getString("placement")),
          row.getString("owner_key"), row.getString("anchor_product_id"), row.getString("component_version"),
          Arrays.asList((String[])array.getArray()), row.getString("fallback_reason"), row.getLong("latency_millis"),
          row.getObject("created_at",OffsetDateTime.class).toInstant());
    } finally { array.free(); }
  }
  private static IllegalStateException failure(SQLException error) { return new IllegalStateException("PostgreSQL recommendation record transaction failed",error); }
}

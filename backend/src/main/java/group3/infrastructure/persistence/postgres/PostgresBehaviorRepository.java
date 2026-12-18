package group3.infrastructure.persistence.postgres;

import group3.application.port.persistence.Repository;
import group3.domain.tracking.BehaviorProfile;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Per-owner behavior snapshots; SQL events and profile updates commit together. */
public final class PostgresBehaviorRepository implements Repository<BehaviorProfile> {
  private final PostgresUnitOfWork tx;
  public PostgresBehaviorRepository(PostgresUnitOfWork tx) { this.tx = tx; }

  @Override public void insert(BehaviorProfile profile) {
    if (write(profile, false) == 0) throw new ConflictException("DUPLICATE_ID");
  }
  void backfill(BehaviorProfile profile) { write(profile, false); }
  @Override public void save(BehaviorProfile profile) {
    if (write(profile,true) == 0) throw new NotFoundException("RESOURCE_NOT_FOUND");
  }
  private int write(BehaviorProfile profile, boolean update) {
    String sql=update ? "UPDATE public.backend_behavior_profiles SET payload=? WHERE owner_key=?"
        : "INSERT INTO public.backend_behavior_profiles(payload,owner_key) VALUES(?,?) ON CONFLICT DO NOTHING";
    try (var statement=tx.connection(true).prepareStatement(sql)) {
      statement.setBytes(1,tx.encodeBehavior(profile)); statement.setString(2,profile.getId());
      return statement.executeUpdate();
    } catch (SQLException e) { throw failure(e); }
  }
  @Override public Optional<BehaviorProfile> findById(String owner) {
    if (owner == null) return Optional.empty();
    var connection = tx.connection(false);
    try {
      // Lock even a missing owner row, so simultaneous first clicks/impressions cannot lose increments.
      if (tx.writableConnection()) {
        try (var lock = connection.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 192214))")) {
          lock.setString(1, owner); lock.executeQuery().close();
        }
      }
      try (var query=connection.prepareStatement("SELECT payload FROM public.backend_behavior_profiles WHERE owner_key=?")) {
        query.setString(1,owner);
        try (var rows=query.executeQuery()) {
          return rows.next() ? Optional.of(tx.decodeBehavior(rows.getBytes(1))) : Optional.empty();
        }
      }
    } catch (SQLException e) { throw failure(e); }
  }
  @Override public List<BehaviorProfile> findAll() {
    try (var query=tx.connection(false).prepareStatement("SELECT payload FROM public.backend_behavior_profiles"); var rows=query.executeQuery()) {
      var result=new ArrayList<BehaviorProfile>();
      while (rows.next()) result.add(tx.decodeBehavior(rows.getBytes(1)));
      return result;
    } catch (SQLException e) { throw failure(e); }
  }
  @Override public void delete(BehaviorProfile profile) {
    try (var statement=tx.connection(true).prepareStatement("DELETE FROM public.backend_behavior_profiles WHERE owner_key=?")) {
      statement.setString(1,profile.getId()); statement.executeUpdate();
    } catch (SQLException e) { throw failure(e); }
  }
  private static IllegalStateException failure(SQLException e) { return new IllegalStateException("PostgreSQL behavior profile transaction failed",e); }
}

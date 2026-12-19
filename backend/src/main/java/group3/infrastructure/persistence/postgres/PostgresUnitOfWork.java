package group3.infrastructure.persistence.postgres;

import group3.application.port.security.AccountCredentials;
import group3.domain.common.BaseEntity;
import group3.domain.tracking.InteractionEvent;
import group3.domain.tracking.BehaviorProfile;
import group3.domain.recommendation.RecommendationRecord;
import group3.infrastructure.persistence.snapshot.SnapshotUnitOfWork;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Optional;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.sql.DataSource;

public final class PostgresUnitOfWork extends SnapshotUnitOfWork implements AccountCredentials {
  private final DataSource dataSource;
  private volatile CachedState cached;
  private boolean initializing = true;

  private final class CachedState {
    final long revision;
    private byte[] payload;
    private State state;
    CachedState(long revision, byte[] payload) { this.revision = revision; this.payload = payload; }
    synchronized State state() {
      if (state == null) { state = decodeState(payload); payload = null; }
      return state;
    }
    synchronized State initializedState() { return state; }
    synchronized void prime(State projected) { state = projected; payload = null; }
  }

  public PostgresUnitOfWork(DataSource dataSource) {
    this.dataSource = dataSource;
    verifySchema();
    // Move legacy events and backfill accounts under the same lock as normal writes.
    run(() -> {
      var events = table("events", false);
      var repository = new PostgresEventRepository(this);
      for (BaseEntity event : events.values()) repository.insert((InteractionEvent) event);
      if (!events.isEmpty()) events.clear();
      var records = table("recommendations", false);
      var recommendationRepository = new PostgresRecommendationRepository(this);
      for (BaseEntity record : records.values()) recommendationRepository.backfill((RecommendationRecord) record);
      if (!records.isEmpty()) records.clear();
      var behaviors = table("behaviors", false);
      var behaviorRepository = new PostgresBehaviorRepository(this);
      for (BaseEntity behavior : behaviors.values()) behaviorRepository.backfill((BehaviorProfile) behavior);
      if (!behaviors.isEmpty()) behaviors.clear();
    });
    initializing = false;
  }

  Connection connection(boolean write) {
    return ((StoreTransaction) transaction(write)).connection();
  }
  boolean writableConnection() { return sqlWritable(); }
  byte[] encodeBehavior(BehaviorProfile profile) { return encodeDetached(profile); }
  BehaviorProfile decodeBehavior(byte[] bytes) { return decodeDetached(bytes); }

  private void verifySchema() {
    try (var connection = dataSource.getConnection();
        var statement = connection.createStatement()) {
      statement.executeQuery("SELECT 1 FROM public.backend_http_session WHERE false").close();
      statement.executeQuery("SELECT 1 FROM public.backend_http_session_attributes WHERE false").close();
      statement.executeQuery("SELECT 1 FROM public.backend_interaction_events WHERE false").close();
      statement.executeQuery("SELECT state_revision FROM public.backend_store_state WHERE false").close();
      statement.executeQuery("SELECT 1 FROM public.backend_recommendation_records WHERE false").close();
      statement.executeQuery("SELECT settled FROM public.backend_recommendation_purchases WHERE false").close();
      statement.executeQuery("SELECT 1 FROM public.backend_behavior_profiles WHERE false").close();
    } catch (SQLException failure) {
      throw new IllegalStateException("Cannot access PostgreSQL backend tables. Check migrations V006, V007 and V008.", failure);
    }
  }

  @Override
  public Optional<Entry> findByEmail(String email) {
    try (Connection connection = dataSource.getConnection()) {
      return PostgresUsers.findByEmail(connection, email);
    } catch (SQLException failure) {
      throw new IllegalStateException("Cannot load PostgreSQL credentials. Check migration V005.", failure);
    }
  }

  @Override
  protected <T> T transact(boolean writable, Function<Transaction, T> action) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setReadOnly(!writable);
      connection.setAutoCommit(false);
      try {
        StoreTransaction transaction = new StoreTransaction(connection, writable);
        T result = action.apply(transaction);
        connection.commit();
        if (transaction.updated != null) publish(transaction.updated);
        return result;
      } catch (SQLException | RuntimeException | Error failure) {
        try {
          connection.rollback();
        } catch (SQLException rollbackFailure) {
          failure.addSuppressed(rollbackFailure);
        }
        throw failure;
      }
    } catch (SQLException failure) {
      throw new IllegalStateException("PostgreSQL store transaction failed", failure);
    }
  }

  @Override public <T> T recommendationRead(Supplier<T> action) { return inTransaction() ? read(action) : recommendationTransaction(false, action); }
  @Override public <T> T catalogRead(Supplier<T> action) { return inTransaction() ? read(action) : recommendationTransaction(false, action); }
  @Override public <T> T recommendationWrite(Supplier<T> action) { return inTransaction() ? write(action) : recommendationTransaction(true, action); }
  @Override public boolean durableRecommendationRecords() { return true; }

  /** The model call happens between these two short transactions, outside the store lock. */
  private <T> T recommendationTransaction(boolean writable, Supplier<T> action) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setReadOnly(!writable);
      if (!writable) connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
      connection.setAutoCommit(false);
      try {
        CachedState snapshot = currentState(connection, writable);
        T result = readSharedSnapshot(snapshot.state(), new StoreTransaction(connection, writable), writable, action);
        connection.commit();
        return result;
      } catch (SQLException | RuntimeException | Error failure) {
        try { connection.rollback(); } catch (SQLException rollback) { failure.addSuppressed(rollback); }
        throw failure;
      }
    } catch (SQLException failure) {
      throw new IllegalStateException("PostgreSQL recommendation transaction failed", failure);
    }
  }

  private CachedState currentState(Connection connection, boolean lock) throws SQLException {
    // The final stock check holds a shared row lock until the independent record is inserted.
    String revisionSql = "SELECT state_revision FROM public.backend_store_state WHERE singleton" + (lock ? " FOR SHARE" : "");
    long revision;
    try (var statement = connection.prepareStatement(revisionSql); var rows = statement.executeQuery()) {
      if (!rows.next()) throw new IllegalStateException("Backend state row is missing");
      revision = rows.getLong(1);
    }
    CachedState existing = cached;
    if (existing != null && existing.revision == revision) return existing;
    synchronized (this) {
      existing = cached;
      if (existing != null && existing.revision == revision) return existing;
      try (var statement = connection.prepareStatement("SELECT state_revision,payload FROM public.backend_store_state WHERE singleton");
           var rows = statement.executeQuery()) {
        if (!rows.next()) throw new IllegalStateException("Backend state row is missing");
        long actualRevision = rows.getLong(1);
        CachedState fresh = new CachedState(actualRevision, rows.getBytes(2));
        publish(fresh);
        return fresh;
      }
    }
  }

  private synchronized void publish(CachedState state) {
    if (cached == null || state.revision > cached.revision) cached = state;
  }

  private final class StoreTransaction implements Transaction {
    private final Connection connection;
    private final boolean writable;
    private CachedState updated;
    private Map<String, Boolean> previousPurchases;
    StoreTransaction(Connection connection, boolean writable) { this.connection = connection; this.writable = writable; }
    Connection connection() { return connection; }
    @Override
    public byte[] load() {
      // Lock before reading so independent backend processes cannot commit competing writes.
      String sql = "SELECT payload FROM public.backend_store_state WHERE singleton"
          + (writable ? " FOR UPDATE" : "");
      try (var statement = connection.prepareStatement(sql);
          var rows = statement.executeQuery()) {
        if (!rows.next()) throw new IllegalStateException("Backend state row is missing");
        return rows.getBytes(1);
      } catch (SQLException failure) {
        throw new IllegalStateException("Cannot load PostgreSQL store state. Check migration V004.", failure);
      }
    }

    @Override
    public void store(byte[] payload) {
      try (var statement = connection.prepareStatement(
          "UPDATE public.backend_store_state SET payload = ?, updated_at = now() WHERE singleton RETURNING state_revision")) {
        statement.setBytes(1, payload);
        try (var rows = statement.executeQuery()) {
          if (!rows.next()) throw new IllegalStateException("Backend state row is missing");
          updated = new CachedState(rows.getLong(1), payload);
        }
      } catch (SQLException failure) {
        throw new IllegalStateException("Cannot save PostgreSQL store state", failure);
      }
    }

    @Override
    public void storeUsers(Collection<BaseEntity> users) {
      PostgresUsers.synchronize(connection, users);
    }

    @Override public void syncRecommendationPurchases(Collection<BaseEntity> orders) {
      PostgresRecommendationPurchases.synchronize(connection, orders, initializing ? null : previousPurchases);
    }
    @Override public void captureRecommendationPurchases(Collection<BaseEntity> orders) {
      previousPurchases = PostgresRecommendationPurchases.purchaseStates(orders);
    }
    @Override public void prepareRecommendationSnapshot(State working) {
      CachedState previous = cached;
      if (updated == null || previous == null) return;
      State initialized = previous.initializedState();
      if (initialized != null) updated.prime(recommendationSnapshot(working, initialized));
    }
  }
}

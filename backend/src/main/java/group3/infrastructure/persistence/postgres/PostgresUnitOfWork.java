package group3.infrastructure.persistence.postgres;

import group3.application.port.security.AccountCredentials;
import group3.domain.common.BaseEntity;
import group3.domain.tracking.InteractionEvent;
import group3.infrastructure.persistence.snapshot.SnapshotUnitOfWork;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Optional;
import java.util.function.Function;
import javax.sql.DataSource;

public final class PostgresUnitOfWork extends SnapshotUnitOfWork implements AccountCredentials {
  private final DataSource dataSource;

  public PostgresUnitOfWork(DataSource dataSource) {
    this.dataSource = dataSource;
    verifySchema();
    // Move legacy events and backfill accounts under the same lock as normal writes.
    run(() -> {
      var events = table("events", false);
      var repository = new PostgresEventRepository(this);
      for (BaseEntity event : events.values()) repository.insert((InteractionEvent) event);
      if (!events.isEmpty()) events.clear();
    });
  }

  Connection connection(boolean write) {
    return ((StoreTransaction) transaction(write)).connection();
  }

  private void verifySchema() {
    try (var connection = dataSource.getConnection();
        var statement = connection.createStatement()) {
      statement.executeQuery("SELECT 1 FROM public.backend_http_session WHERE false").close();
      statement.executeQuery("SELECT 1 FROM public.backend_http_session_attributes WHERE false").close();
      statement.executeQuery("SELECT 1 FROM public.backend_interaction_events WHERE false").close();
    } catch (SQLException failure) {
      throw new IllegalStateException("Cannot access PostgreSQL session or event tables. Check migration V006.", failure);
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
        T result = action.apply(new StoreTransaction(connection, writable));
        connection.commit();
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

  private record StoreTransaction(Connection connection, boolean writable) implements Transaction {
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
          "UPDATE public.backend_store_state SET payload = ?, updated_at = now() WHERE singleton")) {
        statement.setBytes(1, payload);
        statement.executeUpdate();
      } catch (SQLException failure) {
        throw new IllegalStateException("Cannot save PostgreSQL store state", failure);
      }
    }

    @Override
    public void storeUsers(Collection<BaseEntity> users) {
      PostgresUsers.synchronize(connection, users);
    }
  }
}

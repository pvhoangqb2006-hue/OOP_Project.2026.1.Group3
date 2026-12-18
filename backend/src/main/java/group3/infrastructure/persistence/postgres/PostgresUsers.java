package group3.infrastructure.persistence.postgres;

import group3.application.port.security.AccountCredentials.Entry;
import group3.domain.account.Role;
import group3.domain.account.Staff;
import group3.domain.account.User;
import group3.domain.common.BaseEntity;
import group3.shared.exception.ConflictException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class PostgresUsers {
  private static final String COLUMNS =
      "backend_user_id, email, password_hash, display_name, phone, role, status, staff_position";
  private static final String UPSERT = """
      INSERT INTO public.users (%s) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT (email) DO UPDATE
      SET password_hash = EXCLUDED.password_hash, display_name = EXCLUDED.display_name,
          phone = EXCLUDED.phone, role = EXCLUDED.role, status = EXCLUDED.status,
          staff_position = EXCLUDED.staff_position, updated_at = now()
      WHERE users.backend_user_id = EXCLUDED.backend_user_id
      """.formatted(COLUMNS);

  private PostgresUsers() {}

  static Optional<Entry> findByEmail(Connection connection, String email) throws SQLException {
    String sql = """
        SELECT backend_user_id, password_hash, role, status
        FROM public.users WHERE email = ? AND backend_user_id IS NOT NULL
        """;
    try (var query = connection.prepareStatement(sql)) {
      query.setString(1, email);
      try (var rows = query.executeQuery()) {
        if (!rows.next()) return Optional.empty();
        return Optional.of(new Entry(rows.getString("backend_user_id"), rows.getString("password_hash"),
            Role.valueOf(rows.getString("role")), "ACTIVE".equals(rows.getString("status"))));
      }
    }
  }

  static void synchronize(Connection connection, Collection<BaseEntity> users) {
    try {
      Map<UUID, Row> existing = loadRows(connection);
      try (var upsert = connection.prepareStatement(UPSERT)) {
        for (BaseEntity entity : users) {
          Row account = Row.fromUser((User) entity);
          if (account.equals(existing.get(account.id()))) continue;
          upsert.setObject(1, account.id());
          upsert.setString(2, account.email());
          upsert.setString(3, account.passwordHash());
          upsert.setString(4, account.name());
          upsert.setString(5, account.phone());
          upsert.setString(6, account.role());
          upsert.setString(7, account.status());
          upsert.setString(8, account.position());
          // An existing SQL account with the same email must keep its own identity and credentials.
          if (upsert.executeUpdate() == 0) throw new ConflictException("EMAIL_EXISTS");
        }
      }
    } catch (SQLException failure) {
      throw new IllegalStateException("Cannot synchronize PostgreSQL accounts. Check migration V005 and grants.",
          failure);
    }
  }

  private static Map<UUID, Row> loadRows(Connection connection) throws SQLException {
    var result = new HashMap<UUID, Row>();
    try (var query = connection.prepareStatement(
        "SELECT " + COLUMNS + " FROM public.users WHERE backend_user_id IS NOT NULL");
        var rows = query.executeQuery()) {
      while (rows.next()) {
        Row row = Row.fromResult(rows);
        result.put(row.id(), row);
      }
    }
    return result;
  }

  private record Row(UUID id, String email, String passwordHash, String name, String phone,
                     String role, String status, String position) {
    static Row fromUser(User user) {
      return new Row(UUID.fromString(user.getId()), user.getEmail(), user.getPasswordHash(),
          user.getFullName(), user.getPhone(), user.getRole().name(), user.getStatus().name(),
          user instanceof Staff staff ? staff.getPosition() : null);
    }

    static Row fromResult(ResultSet row) throws SQLException {
      return new Row(row.getObject("backend_user_id", UUID.class), row.getString("email"),
          row.getString("password_hash"), row.getString("display_name"), row.getString("phone"),
          row.getString("role"), row.getString("status"), row.getString("staff_position"));
    }
  }
}

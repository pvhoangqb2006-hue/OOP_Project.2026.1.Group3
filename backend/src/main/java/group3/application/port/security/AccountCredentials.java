package group3.application.port.security;

import group3.domain.account.Role;
import java.util.Optional;

/** Loads the stored credentials for a normalized email address. */
public interface AccountCredentials {
  Optional<Entry> findByEmail(String email);

  record Entry(String userId, String passwordHash, Role role, boolean active) {}
}

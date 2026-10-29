package group3.infrastructure.security;

import group3.application.port.security.CredentialHasher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public final class SpringCredentialHasher implements CredentialHasher {
  private final PasswordEncoder encoder;

  public SpringCredentialHasher(PasswordEncoder encoder) {
    this.encoder = encoder;
  }

  public String encode(String value) {
    return encoder.encode(value);
  }

  public boolean matches(String value, String encoded) {
    return value != null && encoder.matches(value, encoded);
  }
}

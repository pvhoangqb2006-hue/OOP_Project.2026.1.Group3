package group3.application.port.security;

public interface CredentialHasher {
  String encode(String password);

  boolean matches(String password, String encoded);
}

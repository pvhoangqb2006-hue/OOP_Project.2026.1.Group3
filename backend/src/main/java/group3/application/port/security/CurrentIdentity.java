package group3.application.port.security;

/** Supplied by a trusted authentication adapter, never by request fields. */
public interface CurrentIdentity {
  String userId();
}

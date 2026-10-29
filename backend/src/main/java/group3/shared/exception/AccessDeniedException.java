package group3.shared.exception;

public class AccessDeniedException extends AppException {

  private static final long serialVersionUID = 1L;

  public AccessDeniedException(String message) {
    super(message);
  }
}

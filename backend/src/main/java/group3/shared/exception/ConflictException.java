package group3.shared.exception;

public class ConflictException extends BusinessRuleException {
  public ConflictException(String code) {
    super(code);
  }
}

package group3.frontend.api;

/** An HTTP failure reported by the backend API. */
public final class ApiException extends RuntimeException {
  private final int statusCode;
  private final String code;
  private final String requestId;

  public ApiException(int statusCode, String code, String requestId) {
    super(message(statusCode, code, requestId));
    this.statusCode = statusCode;
    this.code = code;
    this.requestId = requestId;
  }

  public int statusCode() {
    return statusCode;
  }

  public String code() {
    return code;
  }

  public String requestId() {
    return requestId;
  }

  private static String message(int statusCode, String code, String requestId) {
    String message = "Backend returned HTTP " + statusCode + " (" + code + ")";
    return requestId == null || requestId.isBlank()
        ? message
        : message + " · request " + requestId;
  }
}

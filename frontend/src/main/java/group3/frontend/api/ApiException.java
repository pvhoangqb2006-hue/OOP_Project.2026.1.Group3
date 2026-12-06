package group3.frontend.api;

public final class ApiException extends RuntimeException {
  private final int statusCode;
  private final String code;
  private final String detail;
  private final String requestId;
  private final boolean retryable;

  public ApiException(int statusCode, String code, String requestId) {
    this(statusCode, code, null, requestId, statusCode == 503);
  }

  public ApiException(
      int statusCode, String code, String detail, String requestId, boolean retryable) {
    super(formatMessage(statusCode, code, requestId));
    this.statusCode = statusCode;
    this.code = code;
    this.detail = detail;
    this.requestId = requestId;
    this.retryable = retryable;
  }

  public int statusCode() {
    return statusCode;
  }

  public String code() {
    return code;
  }

  public String detail() {
    return detail;
  }

  public String requestId() {
    return requestId;
  }

  public boolean retryable() {
    return retryable;
  }

  public String friendlyMessage() {
    if (code == null) {
      return getMessage();
    }
    return switch (code) {
      case "INVALID_CREDENTIALS" -> "Email or password is incorrect.";
      case "EMAIL_EXISTS" -> "An account with this email already exists.";
      case "ACCOUNT_SWITCH_REQUIRES_LOGOUT" -> "Please sign out before signing in to another account.";
      case "AUTHENTICATION_REQUIRED" -> "Please sign in to continue.";
      case "FORBIDDEN" -> "You do not have permission to perform this action.";
      case "CSRF_INVALID" -> "Your session security token expired. Please reload and try again.";
      case "RESOURCE_NOT_FOUND" -> "The requested item could not be found.";
      case "INVALID_INPUT" -> "Please check your inputs and try again.";
      case "CURSOR_EXPIRED" -> "The product list changed. Reloading from the first page.";
      case "CART_REVISION_MISMATCH" -> "Your cart changed in the meantime. Please review and try again.";
      case "QUOTE_EXPIRED" -> "Your checkout quote expired. Please refresh your cart to get a new quote.";
      case "PAYMENT_DECLINED" -> "Payment was declined. Your cart has been kept so you can try again.";
      case "OPERATION_IN_PROGRESS" -> "A previous payment is still being processed. Please check your orders.";
      case "WISHLIST_FULL" -> "Your favorites list is full (maximum 200 items).";
      case "INVALID_PRICE_RANGE" -> "Minimum price cannot be greater than maximum price.";
      case "REFUND_EXISTS" -> "A refund request already exists for this order.";
      case "INVALID_ORDER_STATE" -> "This action is not available for the order's current status.";
      case "REVERSAL_REQUIRED" -> "This order cannot be cancelled right now while a payment or shipment is in progress.";
      case "SERVICE_UNAVAILABLE" -> "The store service is temporarily unavailable. Please try again.";
      default -> getMessage();
    };
  }

  private static String formatMessage(int statusCode, String code, String requestId) {
    String message = "Backend returned HTTP " + statusCode + " (" + code + ")";
    return requestId == null || requestId.isBlank()
        ? message
        : message + " · request " + requestId;
  }
}

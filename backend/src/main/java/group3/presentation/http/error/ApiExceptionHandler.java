package group3.presentation.http.error;

import group3.shared.exception.AccessDeniedException;
import group3.shared.exception.AppException;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.ValidationException;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public final class ApiExceptionHandler {
  public static void write(
      HttpServletResponse response, int status, String code, HttpServletRequest request)
      throws IOException {
    response.setStatus(status);
    response.setContentType("application/problem+json");
    response
        .getWriter()
        .write(
            "{\"status\":"
                + status
                + ",\"title\":\""
                + code
                + "\",\"code\":\""
                + code
                + "\",\"request_id\":\""
                + request.getAttribute("request_id")
                + "\",\"retryable\":false}");
  }

  @ExceptionHandler(AppException.class)
  ResponseEntity<ProblemDetail> domain(AppException error, HttpServletRequest request) {
    String code = error.getMessage();
    if (code == null || !code.matches("[A-Z_]+"))
      code =
          error instanceof ValidationException
              ? "INVALID_INPUT"
              : error instanceof AccessDeniedException ? "FORBIDDEN" : "BUSINESS_RULE_VIOLATION";
    int status =
        error instanceof NotFoundException
            ? 404
            : error instanceof AccessDeniedException
                ? ("AUTHENTICATION_REQUIRED".equals(code) ? 401 : 403)
                : error instanceof ValidationException
                    ? 422
                    : "CART_REVISION_MISMATCH".equals(code) ? 412 : 409;
    return problem(status, code, request);
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ProblemDetail> authentication(
      AuthenticationException error, HttpServletRequest request) {
    return problem(401, "INVALID_CREDENTIALS", request);
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    IllegalArgumentException.class,
    org.springframework.web.bind.MissingRequestHeaderException.class,
    org.springframework.web.bind.MissingServletRequestParameterException.class,
    org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class
  })
  ResponseEntity<ProblemDetail> malformed(Exception error, HttpServletRequest request) {
    return problem(400, "MALFORMED_REQUEST", request);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> unexpected(Exception error, HttpServletRequest request) {
    return problem(503, "SERVICE_UNAVAILABLE", request);
  }

  private ResponseEntity<ProblemDetail> problem(
      int status, String code, HttpServletRequest request) {
    ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(status), code);
    detail.setTitle(code);
    detail.setProperty("code", code);
    detail.setProperty("request_id", request.getAttribute("request_id"));
    detail.setProperty("retryable", status == 503);
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(detail);
  }
}

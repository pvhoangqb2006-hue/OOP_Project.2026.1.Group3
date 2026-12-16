package group3.web.mvc;

import group3.shared.exception.AppException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.AuthenticationException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@ControllerAdvice(basePackages = "group3.web")
@Order(0)
class StorefrontExceptionAdvice {
  @ExceptionHandler({AppException.class, IllegalArgumentException.class, AuthenticationException.class})
  String formError(
      RuntimeException error,
      HttpServletRequest request,
      HttpServletResponse response,
      Model model) {
    response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
    String message =
        error instanceof AuthenticationException ? "Email or password is incorrect." : error.getMessage();
    model.addAttribute("problem", message == null ? "Please review your entries and try again." : message);
    model.addAttribute("back", StorefrontRedirects.destination(request.getParameter("back")));
    return "problem";
  }
}

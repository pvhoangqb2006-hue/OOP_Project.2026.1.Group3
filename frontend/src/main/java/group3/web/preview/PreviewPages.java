package group3.web.preview;

import group3.web.PreviewScreen;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@Profile("demo & web-preview & !postgres")
class PreviewPages {
  private final PreviewScenario scenario;
  private final String ticket;

  PreviewPages(PreviewScenario scenario, @Value("${fashion.web.preview.ticket:}") String ticket) {
    this.scenario = scenario;
    this.ticket = ticket;
  }

  @GetMapping(value = "/", params = {"preview", "ticket"})
  ResponseEntity<Void> open(
      @RequestParam String preview,
      @RequestParam("ticket") String suppliedTicket,
      HttpServletRequest request,
      HttpServletResponse response) {
    if (!"127.0.0.1".equals(request.getRemoteAddr()) || ticket.isBlank()
        || !MessageDigest.isEqual(
            ticket.getBytes(StandardCharsets.UTF_8), suppliedTicket.getBytes(StandardCharsets.UTF_8))) {
      return ResponseEntity.notFound().build();
    }
    URI location = scenario.prepare(PreviewScreen.parse(preview), request, response);
    return ResponseEntity.status(HttpStatus.SEE_OTHER).location(location).build();
  }
}

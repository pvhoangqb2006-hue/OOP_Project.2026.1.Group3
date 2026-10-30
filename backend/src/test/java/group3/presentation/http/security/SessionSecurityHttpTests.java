package group3.presentation.http.security;

import group3.support.http.HttpTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử HTTP riêng cho SessionSecurityHttp. */
class SessionSecurityHttpTests extends HttpTestSupport {
  @Test
  void mutationWithoutCsrfAndCrossOriginBootstrapAreRejected() throws Exception {
    Client client = new Client();
    assertEquals(
        403,
        client
            .send(
                "POST",
                "/api/v1/auth/register",
                Map.of(
                    "email",
                    "x@example.test",
                    "password",
                    password,
                    "full_name",
                    "Buyer",
                    "phone",
                    "0901000003"))
            .statusCode());
    assertEquals(
        403,
        client
            .send(
                "POST", "/api/v1/session", Map.of(), Map.of("Origin", "https://untrusted.example"))
            .statusCode());
  }
}

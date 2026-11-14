package group3.presentation.http.security;

import group3.support.http.HttpTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử HTTP riêng cho SessionSecurityHttp. */
@TestPropertySource(properties = "fashion.web.allowed-origins=http://localhost:5173")
class SessionSecurityHttpTests extends HttpTestSupport {
  @Test
  void configuredFrontendCanBootstrapAndSendCredentialedRequestsWithCsrf() throws Exception {
    Client client = new Client();
    String origin = "http://localhost:5173";
    String register = "/api/v1/auth/register";
    var preflight = client.send("OPTIONS", register, null, Map.of(
        "Origin", origin,
        "Access-Control-Request-Method", "POST",
        "Access-Control-Request-Headers", "Content-Type, X-CSRF-TOKEN"));
    assertEquals(200, preflight.statusCode(), preflight.body());
    assertEquals(origin, preflight.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
    assertEquals("true", preflight.headers().firstValue("Access-Control-Allow-Credentials").orElseThrow());

    var boot = client.send("POST", "/api/v1/session", Map.of(), Map.of("Origin", origin));
    assertEquals(200, boot.statusCode(), boot.body());
    assertEquals(origin, boot.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
    assertTrue(client.cookie("JSESSIONID").isPresent());
    var body = Map.of("email", "cors@example.test", "password", password,
        "full_name", "Buyer", "phone", "0901000003");
    assertEquals(403, client.send("POST", register, body, Map.of("Origin", origin)).statusCode());
    String csrf = json.readTree(boot.body()).get("csrf_token").asString();
    assertEquals(201, client.send("POST", register, body,
        Map.of("Origin", origin, "X-CSRF-TOKEN", csrf)).statusCode());
  }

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

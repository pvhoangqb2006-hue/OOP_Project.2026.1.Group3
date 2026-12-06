package group3.frontend.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import group3.frontend.api.dto.AuthDtos.LoginResponse;
import group3.frontend.api.dto.AuthDtos.SessionResponse;
import group3.frontend.api.dto.AuthDtos.User;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthApiTest {
  private HttpServer server;
  private ApiClient client;
  private AuthApi authApi;

  private final AtomicInteger sessionCalls = new AtomicInteger();
  private final AtomicReference<String> lastMethod = new AtomicReference<>();
  private final AtomicReference<String> lastCsrf = new AtomicReference<>();
  private final AtomicReference<String> lastBody = new AtomicReference<>();

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/api/v1/session", this::handleSession);
    server.createContext("/api/v1/auth/register", this::handleRegister);
    server.createContext("/api/v1/auth/login", this::handleLogin);
    server.createContext("/api/v1/auth/logout", this::handleLogout);
    server.createContext("/api/v1/users/me/password", this::handlePassword);
    server.createContext("/api/v1/users/me", this::handleMe);
    server.start();
    client = new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
    authApi = new AuthApi(client);
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void registerLoginProfileUpdatePasswordChangeAndLogoutRotateCsrfProperly() throws Exception {
    SessionResponse initial = authApi.bootstrapSession();
    assertEquals("csrf-guest-1", client.csrfToken());
    assertFalse(initial.authenticated());

    User registered = authApi.register("buyer@example.test", "secret123", "Buyer One", "0901000003");
    assertEquals("buyer@example.test", registered.email());
    assertEquals("csrf-guest-1", lastCsrf.get());
    assertTrue(lastBody.get().contains("\"full_name\":\"Buyer One\""));

    LoginResponse login = authApi.login("buyer@example.test", "secret123");
    assertEquals("CUSTOMER", login.user().role());
    assertEquals("csrf-auth-1", client.csrfToken());

    User me = authApi.getMyProfile();
    assertEquals("Buyer One", me.fullName());

    User updated = authApi.updateMyProfile("Buyer Renamed", "0901000099");
    assertEquals("PATCH", lastMethod.get());
    assertEquals("csrf-auth-1", lastCsrf.get());
    assertEquals("Buyer Renamed", updated.fullName());
    assertEquals("0901000099", updated.phone());

    authApi.changePassword("secret123", "newsecret123");
    assertEquals("POST", lastMethod.get());
    assertEquals("csrf-auth-1", lastCsrf.get());
    assertTrue(lastBody.get().contains("\"old_password\":\"secret123\""));
    assertTrue(lastBody.get().contains("\"new_password\":\"newsecret123\""));

    SessionResponse afterLogout = authApi.logoutAndStartGuestSession();
    assertFalse(afterLogout.authenticated());
    assertEquals("guest-profile-2", afterLogout.profileId());
    assertEquals("csrf-guest-2", client.csrfToken());
    assertEquals(2, sessionCalls.get());
  }

  @Test
  void loginFailureThrowsFriendlyApiException() throws Exception {
    authApi.bootstrapSession();
    ApiException error =
        assertThrows(
            ApiException.class, () -> authApi.login("wrong@example.test", "bad-password"));
    assertEquals(401, error.statusCode());
    assertEquals("INVALID_CREDENTIALS", error.code());
    assertEquals("Email or password is incorrect.", error.friendlyMessage());
  }

  private void handleSession(HttpExchange exchange) throws IOException {
    int call = sessionCalls.incrementAndGet();
    respond(
        exchange,
        200,
        """
        {"session_id":"sess-%d","csrf_token":"csrf-guest-%d","authenticated":false,"profile_id":"guest-profile-%d"}
        """
            .formatted(call, call, call));
  }

  private void handleRegister(HttpExchange exchange) throws IOException {
    capture(exchange);
    respond(
        exchange,
        201,
        """
        {"user_id":"u-1","email":"buyer@example.test","full_name":"Buyer One","phone":"0901000003","role":"CUSTOMER","status":"ACTIVE"}
        """);
  }

  private void handleLogin(HttpExchange exchange) throws IOException {
    capture(exchange);
    if (lastBody.get().contains("wrong@example.test")) {
      respond(
          exchange,
          401,
          """
          {"status":401,"code":"INVALID_CREDENTIALS","request_id":"req-auth-1","retryable":false}
          """);
      return;
    }
    respond(
        exchange,
        200,
        """
        {
          "user":{"user_id":"u-1","email":"buyer@example.test","full_name":"Buyer One","phone":"0901000003","role":"CUSTOMER","status":"ACTIVE"},
          "csrf_token":"csrf-auth-1"
        }
        """);
  }

  private void handleLogout(HttpExchange exchange) throws IOException {
    capture(exchange);
    respond(
        exchange,
        200,
        """
        {"authenticated":false,"csrf_token":"csrf-after-logout","session_id":"sess-logout"}
        """);
  }

  private void handleMe(HttpExchange exchange) throws IOException {
    capture(exchange);
    if ("PATCH".equals(exchange.getRequestMethod())) {
      respond(
          exchange,
          200,
          """
          {"user_id":"u-1","email":"buyer@example.test","full_name":"Buyer Renamed","phone":"0901000099","role":"CUSTOMER","status":"ACTIVE"}
          """);
    } else {
      respond(
          exchange,
          200,
          """
          {"user_id":"u-1","email":"buyer@example.test","full_name":"Buyer One","phone":"0901000003","role":"CUSTOMER","status":"ACTIVE"}
          """);
    }
  }

  private void handlePassword(HttpExchange exchange) throws IOException {
    capture(exchange);
    exchange.sendResponseHeaders(204, -1);
    exchange.close();
  }

  private void capture(HttpExchange exchange) throws IOException {
    lastMethod.set(exchange.getRequestMethod());
    lastCsrf.set(exchange.getRequestHeaders().getFirst("X-CSRF-TOKEN"));
    lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(status, bytes.length);
    try (var output = exchange.getResponseBody()) {
      output.write(bytes);
    }
  }
}

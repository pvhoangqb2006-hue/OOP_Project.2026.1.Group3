package group3.presentation.http.account;

import group3.support.http.HttpTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Đăng nhập/đăng xuất qua cookie và CSRF, kiểm tra mật khẩu sai và ngăn đổi tài khoản ngầm. */
class AuthenticationHttpTests extends HttpTestSupport {
  @Test
  void invalidCredentialsDoNotCreateAuthenticatedSession() throws Exception {
    Client client = new Client();
    client.bootstrap();
    var response = client.send("POST", "/api/v1/auth/login",
        Map.of("email", "missing@example.test", "password", "wrong"));
    assertEquals(401, response.statusCode());
    assertEquals("INVALID_CREDENTIALS", json.readTree(response.body()).get("code").asString());
    assertEquals(401, client.send("GET", "/api/v1/users/me", null).statusCode());
  }

  @Test
  void cannotSwitchAccountsWithoutLogout() throws Exception {
    Client client = new Client();
    client.registerAndLogin();
    assertEquals(409, client.send("POST", "/api/v1/auth/login",
        Map.of("email", "different@example.test", "password", password)).statusCode());
    assertEquals(200, client.send("POST", "/api/v1/auth/logout", Map.of()).statusCode());
    assertEquals(401, client.send("GET", "/api/v1/users/me", null).statusCode());
  }
}

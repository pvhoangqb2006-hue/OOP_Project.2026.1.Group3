package group3.presentation.http.account;

import group3.support.http.HttpTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Đổi mật khẩu qua HTTP: sai mật khẩu cũ bị từ chối, sau khi đổi chỉ mật khẩu mới đăng nhập được. */
class PasswordHttpTests extends HttpTestSupport {
  @Test
  void changedPasswordReplacesOldOne() throws Exception {
    String changed = "another-password-456";
    Client client = new Client();
    client.registerAndLogin();
    String email =
        json.readTree(client.send("GET", "/api/v1/users/me", null).body()).get("email").asString();
    var wrong =
        client.send(
            "POST",
            "/api/v1/users/me/password",
            Map.of("old_password", "not-the-password", "new_password", changed));
    assertEquals(403, wrong.statusCode(), wrong.body());
    var accepted =
        client.send(
            "POST",
            "/api/v1/users/me/password",
            Map.of("old_password", password, "new_password", changed));
    assertEquals(204, accepted.statusCode(), accepted.body());
    assertEquals(200, client.send("GET", "/api/v1/users/me", null).statusCode());
    client.logout();
    assertEquals(401, client.login(email, password).statusCode());
    var relogged = client.login(email, changed);
    assertEquals(200, relogged.statusCode(), relogged.body());
  }
}

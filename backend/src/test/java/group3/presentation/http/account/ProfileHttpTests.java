package group3.presentation.http.account;

import group3.support.http.HttpTestSupport;
import group3.domain.account.User;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử HTTP riêng cho ProfileHttp. */
class ProfileHttpTests extends HttpTestSupport {
  @Test
  void requestCannotOverrideIdentityAndDeletedAccountLosesAccess() throws Exception {
    Client client = new Client();
    client.registerAndLogin();
    var me = json.readTree(client.send("GET", "/api/v1/users/me", null).body());
    String id = me.get("user_id").asString();
    var malformed =
        client.send(
            "PATCH",
            "/api/v1/users/me",
            Map.of("full_name", "New", "phone", "0901000003", "user_id", "someone-else"));
    assertEquals(400, malformed.statusCode(), malformed.body());
    tx.run(
        () -> {
          User user = users.getById(id);
          user.delete();
          users.save(user);
        });
    assertEquals(403, client.send("GET", "/api/v1/cart", null).statusCode());
  }
}

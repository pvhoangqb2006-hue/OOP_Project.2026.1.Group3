package group3.presentation.http.security;

import group3.support.http.HttpTestSupport;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** API quản trị chỉ dành cho nhân viên/quản lý; khách hàng và khách chưa đăng nhập bị chặn. */
class AdminAccessHttpTests extends HttpTestSupport {
  @Test
  void adminEndpointsRequireStaffRole() throws Exception {
    Client anonymous = new Client();
    anonymous.bootstrap();
    assertEquals(401, anonymous.send("GET", "/api/v1/admin/orders", null).statusCode());

    Client customer = new Client();
    customer.registerAndLogin();
    var forbidden = customer.send("GET", "/api/v1/admin/vouchers", null);
    assertEquals(403, forbidden.statusCode(), forbidden.body());
    assertEquals("FORBIDDEN", json.readTree(forbidden.body()).get("code").asString());
    assertEquals(
        403, customer.send("POST", "/api/v1/admin/payments/reconciliation", Map.of()).statusCode());

    Client manager = new Client();
    var logged = manager.login(seedManager(), password);
    assertEquals(200, logged.statusCode(), logged.body());
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    String code = "HTTP" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    var created =
        manager.send(
            "POST",
            "/api/v1/admin/vouchers",
            Map.of(
                "code", code,
                "type", "FIXED",
                "min_order_value", 100000,
                "expiry_date", today.plusDays(7).toString(),
                "remaining_uses", 5,
                "amount", 20000));
    assertEquals(201, created.statusCode(), created.body());
    assertEquals(code, json.readTree(created.body()).get("code").asString());
    var report =
        manager.send(
            "GET",
            "/api/v1/admin/reports/sales?from=" + today.minusDays(30) + "&to=" + today,
            null);
    assertEquals(200, report.statusCode(), report.body());
    var reconciliation = manager.send("POST", "/api/v1/admin/payments/reconciliation", Map.of());
    assertEquals(200, reconciliation.statusCode(), reconciliation.body());
  }
}

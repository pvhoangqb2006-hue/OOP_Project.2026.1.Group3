package group3.integration.console;

import group3.presentation.console.BackendConsole;
import group3.presentation.console.ConsoleBackend;
import group3.domain.account.Role;
import group3.domain.order.OrderStatus;
import group3.shared.money.Money;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Scanner;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm tra liên kết toàn hệ thống bằng chính các phím nhập, không gọi tắt các thao tác trong menu. */
class ConsoleWorkflowTests {
  @Test
  void customerCheckoutStaffDeliveryAndManagerRefundWorkInOneConsoleSession() {
    var backend = new ConsoleBackend(Clock.fixed(Instant.parse("2026-10-30T00:00:00Z"), ZoneOffset.UTC));
    String commands = String.join("\n",
        // Khách: thêm 2 áo đầu tiên, thanh toán thẻ với voucher GIAM20K.
        "1", "customer@demo.local", "Demo123!", "3", "2", "1", "1", "2", "4",
        "Người mua", "0901000003", "Số 1", "Hà Nội", "2", "GIAM20K", "1", "0", "0",
        // Nhân viên: tạo vận đơn cho đơn đầu tiên rồi giao xong.
        "2", "staff@demo.local", "Demo123!", "6", "3", "1", "4", "1", "0", "0",
        // Khách: yêu cầu hoàn tiền cho đơn đã giao.
        "1", "customer@demo.local", "Demo123!", "4", "5", "1", "Trả hàng", "0", "0",
        // Quản lý: duyệt hoàn và xem báo cáo trong ngày.
        "3", "manager@demo.local", "Demo123!", "9", "2", "1", "Đồng ý", "0",
        "11", "2026-10-30", "2026-10-30", "0", "0", "");
    var bytes = new ByteArrayOutputStream();
    try (Scanner scanner = new Scanner(commands);
         PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
      new BackendConsole(backend, scanner, output).run();
    }
    String transcript = bytes.toString(StandardCharsets.UTF_8);
    assertFalse(transcript.contains("Không thực hiện được"), transcript);
    assertTrue(transcript.contains("Đã xử lý yêu cầu hoàn tiền"), transcript);
    backend.login(Role.MANAGER, "manager@demo.local", "Demo123!");
    assertEquals(OrderStatus.REFUNDED, backend.orders.viewAllOrders().getFirst().getStatus());
    assertEquals(20, backend.inventory.manageStorage().getFirst().getStock());
    var report = backend.reports.viewReport(LocalDate.of(2026, 10, 30), LocalDate.of(2026, 10, 30));
    assertEquals(1, report.totalOrders());
    assertEquals(Money.ZERO, report.revenue());
    assertEquals(Money.of(310000), report.refundedAmount());
    assertEquals(1, backend.gateway.chargeCount());
  }
}

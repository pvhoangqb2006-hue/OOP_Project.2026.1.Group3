package group3.presentation.console;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Scanner;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Menu theo vai trò, xử lý đăng nhập sai và kết thúc luồng nhập. */
class ConsoleMenuTests {
  @Test
  void staffCannotSeeManagerActionsAndInvalidInputDoesNotCrashMenu() {
    var output = run("bad\n2\nstaff@demo.local\nDemo123!\n0\n0\n");
    assertTrue(output.contains("Đăng nhập thành công"));
    assertTrue(output.contains("Nhập số nguyên"));
    assertTrue(output.contains("XỬ LÝ") || output.contains("Đơn hàng / giao hàng"));
    assertFalse(output.contains("8. Duyệt thay đổi"));
    assertTrue(output.contains("Đã thoát chương trình"));
  }

  @Test
  void wrongRoleReturnsToLoginAndEofExitsFromInsideMenu() {
    var output = run("3\ncustomer@demo.local\nDemo123!\n1\ncustomer@demo.local\nDemo123!\n3\n");
    assertTrue(output.contains("ROLE_MISMATCH"));
    assertTrue(output.contains("GIỎ HÀNG"));
    assertTrue(output.contains("Đã kết thúc đầu vào"));
    assertTrue(output.contains("Đã thoát chương trình"));
  }

  private String run(String commands) {
    var bytes = new ByteArrayOutputStream();
    try (Scanner scanner = new Scanner(commands);
         PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
      new BackendConsole(new ConsoleBackend(Clock.systemUTC()), scanner, output).run();
    }
    return bytes.toString(StandardCharsets.UTF_8);
  }
}

package group3.integration.console;

import group3.presentation.console.BackendConsole;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Chạy main trong JVM khác mã hóa để kiểm tra cả byte UTF-8 nhập và xuất tiếng Việt. */
class ConsoleEncodingTests {
  @TempDir Path temporary;

  @Test
  void vietnameseInputAndOutputStayUtf8EvenWhenJvmStdoutUsesOemEncoding() throws Exception {
    String executable = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
    Path java = Path.of(System.getProperty("java.home"), "bin", executable);
    Path transcriptFile = temporary.resolve("console.txt");
    Process process = new ProcessBuilder(java.toString(), "-Dfile.encoding=windows-1252",
        "-Dstdin.encoding=IBM437", "-Dstdout.encoding=IBM437", "-Dstderr.encoding=IBM437",
        "-cp", System.getProperty("java.class.path"), BackendConsole.class.getName())
        .redirectErrorStream(true).redirectOutput(transcriptFile.toFile()).start();
    try {
      String commands = String.join("\n", "4", "encoding@example.test", "Demo123!", "Nguyễn Ánh",
          "0912345678", "1", "encoding@example.test", "Demo123!", "2", "1", "0", "0", "0", "");
      try (var stdin = process.getOutputStream()) {
        stdin.write(commands.getBytes(StandardCharsets.UTF_8));
      }
      assertTrue(process.waitFor(20, TimeUnit.SECONDS), "Console phải kết thúc sau lựa chọn thoát.");
      String transcript = Files.readString(transcriptFile, StandardCharsets.UTF_8);
      assertEquals(0, process.exitValue(), transcript);
      assertTrue(transcript.contains("FASHION STORE - KIỂM TRA BACKEND CONSOLE"), transcript);
      assertTrue(transcript.contains("Đăng nhập thành công: Nguyễn Ánh - Khách hàng"), transcript);
      assertFalse(transcript.contains("Không thực hiện được"), transcript);
    } finally {
      process.destroyForcibly();
    }
  }
}

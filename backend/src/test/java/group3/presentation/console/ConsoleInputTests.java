package group3.presentation.console;

import group3.shared.money.Money;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.Scanner;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Nhập sai phải yêu cầu nhập lại, EOF phải thoát thay vì lặp vô hạn hoặc tạo dữ liệu giả. */
class ConsoleInputTests {
  @Test
  void retriesInvalidIntegersMoneyDatesAndBlankText() {
    try (Scanner scanner = new Scanner("bad\n999999999999\n-1\n2\nNaN\n-10\n12.345\n150000\n2026-02-30\n2026-10-30\n\n An \n");
         PrintStream output = new PrintStream(new ByteArrayOutputStream())) {
      var input = new ConsoleInput(scanner, output);
      assertEquals(2, input.integer("", 0, 3));
      assertEquals(Money.of(150000), input.money(""));
      assertEquals(LocalDate.of(2026, 10, 30), input.date(""));
      assertEquals("An", input.required(""));
      assertThrows(NoSuchElementException.class, () -> input.integer("", 1, 3));
    }
  }
}

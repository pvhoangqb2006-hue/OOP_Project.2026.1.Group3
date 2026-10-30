package group3.presentation.console;

import group3.shared.exception.ValidationException;
import group3.shared.money.Money;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;
import java.util.Scanner;

/** Đọc theo dòng để tránh lỗi trộn nextInt()/nextLine(); EOF kết thúc cả chương trình. */
final class ConsoleInput {
  private final Scanner scanner;
  private final PrintStream out;

  ConsoleInput(Scanner scanner, PrintStream out) {
    this.scanner = scanner;
    this.out = out;
  }

  String line(String prompt) {
    out.print(prompt);
    if (!scanner.hasNextLine()) throw new NoSuchElementException("Đã kết thúc đầu vào.");
    return scanner.nextLine().trim();
  }

  String required(String prompt) {
    while (true) {
      String text = line(prompt);
      if (!text.isEmpty()) return text;
      out.println("Không được để trống.");
    }
  }

  int integer(String prompt, int min, int max) {
    while (true) {
      try {
        int number = Integer.parseInt(line(prompt));
        if (number >= min && number <= max) return number;
      } catch (NumberFormatException ignored) {
        // Báo chung cho dữ liệu không phải số và số vượt giới hạn.
      }
      out.printf("Nhập số nguyên từ %d đến %d.%n", min, max);
    }
  }

  Money money(String prompt) {
    while (true) {
      try {
        Money value = new Money(new BigDecimal(line(prompt)), "VND");
        if (!value.isZero()) return value;
      } catch (NumberFormatException | ValidationException ignored) {
        // Nhập lại tiền sai định dạng, số âm hoặc nhiều hơn hai chữ số thập phân.
      }
      out.println("Nhập số tiền VND dương, tối đa 2 chữ số thập phân (ví dụ 150000).");
    }
  }

  LocalDate date(String prompt) {
    while (true) {
      try {
        return LocalDate.parse(line(prompt));
      } catch (DateTimeParseException ignored) {
        out.println("Ngày không hợp lệ; dùng yyyy-MM-dd (ví dụ 2026-10-30).");
      }
    }
  }
}

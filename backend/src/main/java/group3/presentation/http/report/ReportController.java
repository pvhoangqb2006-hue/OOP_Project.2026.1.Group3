package group3.presentation.http.report;

import group3.application.report.ReportService;
import group3.presentation.contract.report.SalesReportResponse;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API báo cáo bán hàng cho quản lý theo khoảng ngày UTC.
 */
@RestController
@RequestMapping("/api/v1/admin/reports")
public final class ReportController {
  // Dịch vụ lập báo cáo bán hàng.
  private final ReportService reports;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ReportController(ReportService reports) {
    this.reports = reports;
  }

  /**
   * Lập báo cáo từ ngày from tới ngày to (định dạng yyyy-MM-dd, bao gồm hai đầu).
   */
  @GetMapping("/sales")
  public SalesReportResponse sales(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return SalesReportResponse.of(reports.viewReport(from, to));
  }
}

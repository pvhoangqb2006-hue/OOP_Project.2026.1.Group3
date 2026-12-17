package group3.configuration.scheduling;

import group3.application.order.PaymentReconciliationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Bật lịch chạy định kỳ cho đối soát thanh toán/hoàn tiền chưa rõ kết quả. Có thể tắt bằng
 * fashion.reconciliation.enabled=false; chu kỳ mặc định là 30 giây.
 */
@Configuration
@EnableScheduling
@Profile({"demo", "postgres"})
@ConditionalOnProperty(
    name = "fashion.reconciliation.enabled",
    havingValue = "true",
    matchIfMissing = true)
public class ReconciliationScheduling {
  // Dịch vụ đối soát được gọi theo lịch.
  private final PaymentReconciliationService reconciliation;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ReconciliationScheduling(PaymentReconciliationService reconciliation) {
    this.reconciliation = reconciliation;
  }

  /**
   * Chạy một lượt đối soát sau mỗi chu kỳ, tính từ khi lượt trước kết thúc.
   */
  @Scheduled(
      fixedDelayString = "${fashion.reconciliation.interval-ms:30000}",
      initialDelayString = "${fashion.reconciliation.interval-ms:30000}")
  public void reconcile() {
    reconciliation.reconcileAll();
  }
}

package group3.presentation.contract.order;

import group3.application.order.PaymentReconciliationService.ReconciliationReport;

/**
 * Kết quả một lượt đối soát thanh toán/hoàn tiền.
 *
 * @param checked Số đơn đã tra cứu.
 * @param confirmed Số đơn được xác nhận sau khi thu tiền thành công.
 * @param failed Số đơn thu tiền thất bại.
 * @param refunded Số đơn hoàn tiền thành công.
 * @param restored Số đơn hoàn tiền bị từ chối, trở lại đã trả.
 * @param unresolved Số đơn vẫn chưa rõ kết quả.
 */
public record ReconciliationResponse(
    int checked, int confirmed, int failed, int refunded, int restored, int unresolved) {
  /**
   * Ánh xạ báo cáo đối soát.
   */
  public static ReconciliationResponse of(ReconciliationReport r) {
    return new ReconciliationResponse(
        r.checked(), r.confirmed(), r.failed(), r.refunded(), r.restored(), r.unresolved());
  }
}

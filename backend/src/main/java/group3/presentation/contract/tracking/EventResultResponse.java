package group3.presentation.contract.tracking;

import group3.application.tracking.TrackingService.EventResult;
import group3.application.tracking.TrackingService.Status;

/**
 * Kết quả xử lý một sự kiện.
 *
 * @param eventId ID sự kiện.
 * @param status ACCEPTED, DUPLICATE hoặc REJECTED.
 * @param code Mã lỗi khi bị từ chối, null trong trường hợp khác.
 */
public record EventResultResponse(String eventId, Status status, String code) {
  /**
   * Ánh xạ kết quả của dịch vụ.
   */
  public static EventResultResponse of(EventResult r) {
    return new EventResultResponse(r.eventId(), r.status(), r.code());
  }
}

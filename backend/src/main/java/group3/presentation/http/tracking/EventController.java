package group3.presentation.http.tracking;

import group3.application.tracking.TrackingService;
import group3.application.tracking.TrackingService.EventCommand;
import group3.application.tracking.TrackingService.EventResult;
import group3.application.tracking.TrackingService.Status;
import group3.presentation.contract.tracking.EventBatchResponse;
import group3.presentation.contract.tracking.EventResultResponse;
import group3.presentation.contract.tracking.TrackEventBatchRequest;
import group3.presentation.contract.tracking.TrackEventRequest;
import group3.shared.validation.Guard;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API nhận sự kiện hành vi (hiển thị, nhấn, xem) từ client. Gửi lại cùng event_id không tạo bản ghi mới.
 */
@RestController
@RequestMapping("/api/v1/events")
public final class EventController {
  // Dịch vụ ghi sự kiện hành vi.
  private final TrackingService tracking;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public EventController(TrackingService tracking) {
    this.tracking = tracking;
  }

  /**
   * Ghi một sự kiện và trả HTTP 202 với trạng thái ACCEPTED hoặc DUPLICATE.
   */
  @PostMapping
  public ResponseEntity<EventResultResponse> track(@RequestBody TrackEventRequest input) {
    return ResponseEntity.accepted()
        .body(EventResultResponse.of(tracking.record(command(input))));
  }

  /**
   * Ghi tối đa 100 sự kiện; từng sự kiện có kết quả riêng.
   */
  @PostMapping("/batch")
  public EventBatchResponse batch(@RequestBody TrackEventBatchRequest input) {
    List<TrackEventRequest> events = Guard.notNull(input.events(), "Events");
    List<EventResult> results =
        tracking.recordBatch(events.stream().map(EventController::command).toList());
    return new EventBatchResponse(
        results.stream().map(EventResultResponse::of).toList(),
        count(results, Status.ACCEPTED),
        count(results, Status.DUPLICATE),
        count(results, Status.REJECTED));
  }

  /**
   * Chuyển dữ liệu HTTP sang lệnh của dịch vụ; sự kiện null được dịch vụ từ chối.
   */
  private static EventCommand command(TrackEventRequest input) {
    return input == null
        ? null
        : new EventCommand(
            input.eventId(),
            input.type(),
            input.articleId(),
            input.recommendationRequestId(),
            input.occurredAt(),
            input.dwellMs());
  }

  /**
   * Đếm kết quả theo trạng thái.
   */
  private static int count(List<EventResult> results, Status status) {
    return (int) results.stream().filter(r -> r.status() == status).count();
  }
}

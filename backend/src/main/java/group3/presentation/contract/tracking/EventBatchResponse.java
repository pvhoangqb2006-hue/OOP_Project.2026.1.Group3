package group3.presentation.contract.tracking;

import java.util.List;

/**
 * Kết quả xử lý một lô sự kiện cùng số lượng theo từng trạng thái.
 *
 * @param results Kết quả từng sự kiện theo thứ tự gửi.
 * @param accepted Số sự kiện được ghi mới.
 * @param duplicates Số sự kiện đã ghi trước đó.
 * @param rejected Số sự kiện bị từ chối.
 */
public record EventBatchResponse(
    List<EventResultResponse> results, int accepted, int duplicates, int rejected) {}

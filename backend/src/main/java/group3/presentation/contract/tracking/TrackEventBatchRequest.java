package group3.presentation.contract.tracking;

import java.util.List;

/**
 * Dữ liệu JSON gửi tối đa 100 sự kiện trong một lần.
 *
 * @param events Danh sách sự kiện.
 */
public record TrackEventBatchRequest(List<TrackEventRequest> events) {}

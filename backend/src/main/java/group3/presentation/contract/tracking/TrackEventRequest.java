package group3.presentation.contract.tracking;

import java.time.Instant;

/**
 * Dữ liệu JSON một sự kiện hành vi client gửi lên.
 *
 * @param eventId UUID do client tạo, dùng để chống ghi trùng.
 * @param type IMPRESSION, CLICK hoặc VIEW.
 * @param articleId ID sản phẩm.
 * @param recommendationRequestId ID lượt gợi ý nếu sản phẩm đến từ gợi ý.
 * @param occurredAt Thời điểm xảy ra theo ISO-8601.
 * @param dwellMs Thời gian xem tính bằng mili giây, chỉ dùng cho VIEW.
 */
public record TrackEventRequest(
    String eventId,
    String type,
    String articleId,
    String recommendationRequestId,
    Instant occurredAt,
    Long dwellMs) {}

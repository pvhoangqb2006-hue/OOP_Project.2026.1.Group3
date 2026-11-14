package group3.application.port.recommendation;

/**
 * Hợp đồng với thành phần gợi ý. Backend gửi ngữ cảnh cùng danh sách ứng viên hợp lệ, thành phần trả thứ hạng
 * sản phẩm; mọi lỗi phải được báo bằng RecommendationException để backend chuyển sang phương án dự phòng.
 */
public interface RecommendationProvider {
  /**
   * Xếp hạng sản phẩm cho ngữ cảnh đã cho.
   */
  RecommendationResult recommend(RecommendationContext context);
}

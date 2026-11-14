package group3.presentation.contract.recommendation;

import group3.application.recommendation.RecommendationService.Recommendations;
import group3.domain.recommendation.RecommendationPlacement;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import java.util.List;

/**
 * Kết quả một lượt gợi ý. Client gửi lại request_id trong sự kiện hiển thị/nhấn của các sản phẩm này.
 *
 * @param requestId ID lượt gợi ý.
 * @param placement Vị trí hiển thị.
 * @param modelVersion Phiên bản đã tạo kết quả.
 * @param fallback Kết quả có đến từ phương án dự phòng hay không.
 * @param fallbackReason Lý do dự phòng, null nếu không dùng.
 * @param items Các sản phẩm theo thứ tự ưu tiên.
 */
public record RecommendationResponse(
    String requestId,
    RecommendationPlacement placement,
    String modelVersion,
    boolean fallback,
    String fallbackReason,
    List<Item> items) {

  /**
   * Một sản phẩm được gợi ý kèm mã lý do.
   *
   * @param article Dữ liệu tóm tắt sản phẩm.
   * @param reasonCode Mã lý do gợi ý.
   */
  public record Item(ArticleSummaryResponse article, String reasonCode) {}

  /**
   * Ánh xạ kết quả của dịch vụ gợi ý.
   */
  public static RecommendationResponse of(Recommendations r) {
    return new RecommendationResponse(
        r.requestId(),
        r.placement(),
        r.componentVersion(),
        r.isFallback(),
        r.fallbackReason(),
        r.items().stream()
            .map(i -> new Item(ArticleSummaryResponse.of(i.product()), i.reasonCode()))
            .toList());
  }
}

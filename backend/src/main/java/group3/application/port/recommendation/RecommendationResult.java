package group3.application.port.recommendation;

import group3.shared.validation.Guard;
import java.util.List;

/**
 * Kết quả từ thành phần gợi ý: phiên bản, danh sách sản phẩm đã xếp hạng, thông tin dự phòng phía thành phần và
 * thời gian xử lý.
 *
 * @param componentVersion Phiên bản thành phần gợi ý.
 * @param items Các sản phẩm theo thứ tự ưu tiên.
 * @param fallbackReason Lý do thành phần tự dùng dự phòng, null nếu không dùng.
 * @param processingMillis Thời gian xử lý thành phần báo về.
 */
public record RecommendationResult(
    String componentVersion, List<Item> items, String fallbackReason, long processingMillis) {

  /**
   * Một sản phẩm được gợi ý.
   *
   * @param productId ID sản phẩm.
   * @param score Điểm xếp hạng, lớn hơn là phù hợp hơn.
   * @param reasonCode Mã lý do hiển thị hoặc kiểm tra.
   */
  public record Item(String productId, double score, String reasonCode) {}

  /**
   * Kiểm tra phiên bản và sao chép danh sách kết quả.
   */
  public RecommendationResult {
    Guard.notBlank(componentVersion, "Version");
    items = List.copyOf(Guard.notNull(items, "Items"));
  }
}

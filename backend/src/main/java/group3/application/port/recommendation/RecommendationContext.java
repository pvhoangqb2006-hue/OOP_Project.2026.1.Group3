package group3.application.port.recommendation;

import group3.domain.recommendation.RecommendationPlacement;
import group3.shared.exception.ValidationException;
import group3.shared.validation.Guard;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Ngữ cảnh gửi cho thành phần gợi ý: vị trí hiển thị, sản phẩm gốc, giỏ hàng, sở thích và các ứng viên đang bán
 * còn hàng. Chủ sở hữu chỉ được gửi dưới dạng mã băm để không lộ ID nội bộ.
 *
 * @param requestId ID lượt gợi ý, dùng để đối chiếu sự kiện hiển thị/nhấn.
 * @param placement Vị trí hiển thị.
 * @param subjectId Mã băm của chủ sở hữu, null với khách chưa có phiên.
 * @param anchor Sản phẩm gốc khi gợi ý liên quan, null với các vị trí khác.
 * @param cartProductIds Các sản phẩm đang có trong giỏ.
 * @param recentProductIds Các sản phẩm vừa tương tác, mới nhất trước.
 * @param preferredCategoryIds Danh mục được quan tâm nhiều nhất.
 * @param preferredBrands Thương hiệu được quan tâm nhiều nhất, chữ thường.
 * @param boughtTogether Số đơn đã giao có mua chung với sản phẩm gốc, theo ID sản phẩm.
 * @param candidates Các sản phẩm được phép trả về.
 * @param limit Số kết quả tối đa cần trả.
 */
public record RecommendationContext(
    String requestId,
    RecommendationPlacement placement,
    String subjectId,
    Candidate anchor,
    List<String> cartProductIds,
    List<String> recentProductIds,
    List<String> preferredCategoryIds,
    List<String> preferredBrands,
    Map<String, Integer> boughtTogether,
    List<Candidate> candidates,
    int limit) {

  /**
   * Thông tin tối thiểu của một sản phẩm ứng viên.
   *
   * @param productId ID sản phẩm.
   * @param categoryId ID danh mục.
   * @param brand Thương hiệu.
   * @param price Giá bán hiện tại.
   * @param soldCount Số lượng đã bán.
   */
  public record Candidate(
      String productId, String categoryId, String brand, BigDecimal price, int soldCount) {}

  /**
   * Kiểm tra các trường bắt buộc, giới hạn 1–50 kết quả và sao chép các tập hợp để ngữ cảnh bất biến.
   */
  public RecommendationContext {
    Guard.notBlank(requestId, "Request ID");
    Guard.notNull(placement, "Placement");
    if (limit < 1 || limit > 50) throw new ValidationException("INVALID_LIMIT");
    cartProductIds = List.copyOf(Guard.notNull(cartProductIds, "Cart"));
    recentProductIds = List.copyOf(Guard.notNull(recentProductIds, "Recent"));
    preferredCategoryIds = List.copyOf(Guard.notNull(preferredCategoryIds, "Categories"));
    preferredBrands = List.copyOf(Guard.notNull(preferredBrands, "Brands"));
    boughtTogether = Map.copyOf(Guard.notNull(boughtTogether, "Bought together"));
    candidates = List.copyOf(Guard.notNull(candidates, "Candidates"));
  }
}

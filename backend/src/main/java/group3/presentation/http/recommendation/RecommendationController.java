package group3.presentation.http.recommendation;

import group3.application.recommendation.RecommendationService;
import group3.domain.recommendation.RecommendationPlacement;
import group3.presentation.contract.recommendation.RecommendationResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API gợi ý cho trang chủ, mục dành cho người dùng và giỏ hàng. Khách chưa có phiên vẫn nhận gợi ý theo
 * độ phổ biến; kết quả luôn chỉ gồm sản phẩm đang bán còn hàng.
 */
@RestController
@RequestMapping("/api/v1/recommendations")
public final class RecommendationController {
  // Dịch vụ điều phối gợi ý.
  private final RecommendationService recommendations;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public RecommendationController(RecommendationService recommendations) {
    this.recommendations = recommendations;
  }

  /**
   * Gợi ý cho trang chủ.
   */
  @GetMapping("/home")
  public RecommendationResponse home(@RequestParam(defaultValue = "8") int limit) {
    return RecommendationResponse.of(
        recommendations.recommend(RecommendationPlacement.HOME, null, limit));
  }

  /**
   * Gợi ý theo sở thích trong hồ sơ hành vi.
   */
  @GetMapping("/personalized")
  public RecommendationResponse personalized(@RequestParam(defaultValue = "8") int limit) {
    return RecommendationResponse.of(
        recommendations.recommend(RecommendationPlacement.PERSONALIZED, null, limit));
  }

  /**
   * Gợi ý bổ sung cho các sản phẩm trong giỏ.
   */
  @GetMapping("/cart")
  public RecommendationResponse cart(@RequestParam(defaultValue = "8") int limit) {
    return RecommendationResponse.of(
        recommendations.recommend(RecommendationPlacement.CART, null, limit));
  }
}

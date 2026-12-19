package group3.application.recommendation;

import group3.application.port.recommendation.RecommendationContext;
import group3.application.port.recommendation.RecommendationContext.Candidate;
import group3.application.port.recommendation.RecommendationProvider;
import group3.application.port.recommendation.RecommendationResult;
import group3.domain.recommendation.RecommendationPlacement;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Bộ gợi ý theo luật chạy ngay trong backend: cộng điểm theo mua chung, cùng danh mục, cùng thương hiệu, giá
 * gần sản phẩm gốc, sở thích trong hồ sơ hành vi và độ bán chạy. Dùng làm bộ gợi ý mặc định khi chưa có thành
 * phần Python và làm phương án dự phòng khi thành phần đó lỗi.
 */
public final class RuleBasedRecommendationProvider implements RecommendationProvider {
  // Phiên bản của bộ luật, được ghi vào bản ghi kiểm tra.
  public static final String VERSION = "rules-1.0";

  /**
   * Điểm của một ứng viên cùng lý do đóng góp nhiều nhất.
   *
   * @param productId ID sản phẩm.
   * @param score Tổng điểm.
   * @param reason Mã lý do chính.
   */
  private record Scored(String productId, double score, String reason) {}

  /**
   * Chấm điểm toàn bộ ứng viên rồi trả các sản phẩm điểm cao nhất theo giới hạn của ngữ cảnh.
   */
  @Override
  public RecommendationResult recommend(RecommendationContext context) {
    long started = System.nanoTime();
    Set<String> recent = Set.copyOf(context.recentProductIds());
    Candidate anchor = context.anchor();
    double personalization = anchor == null ? 1.0
        : Math.min(0.8, 0.25 * recent.stream().filter(id -> !id.equals(anchor.productId())).count());
    if (context.placement() == RecommendationPlacement.PERSONALIZED)
      personalization = recent.isEmpty() ? 0.0 : Math.min(0.8, 0.2 + 0.15 * recent.size());
    final double personalWeight = personalization;
    List<RecommendationResult.Item> items =
        context.candidates().stream()
            .map(candidate -> score(context, candidate, recent, personalWeight))
            .sorted(
                Comparator.comparingDouble(Scored::score)
                    .reversed()
                    .thenComparing(Scored::productId))
            .limit(context.limit())
            .map(s -> new RecommendationResult.Item(s.productId(), s.score(), s.reason()))
            .toList();
    return new RecommendationResult(
        VERSION, items, null, (System.nanoTime() - started) / 1_000_000);
  }

  /**
   * Cộng điểm từng tiêu chí và giữ lại tiêu chí có điểm cao nhất làm lý do hiển thị.
   */
  private Scored score(RecommendationContext context, Candidate candidate, Set<String> recent, double personalization) {
    double total = Math.log1p(Math.max(0, candidate.soldCount())) * 0.5;
    if (context.placement() == RecommendationPlacement.PERSONALIZED) total *= 1 - personalization;
    String reason = "POPULAR";
    double best = total;
    Candidate anchor = context.anchor();
    if (anchor != null) {
      double relatedWeight = 1.0 - personalization;
      double bought = 4.0 * context.boughtTogether().getOrDefault(candidate.productId(), 0) * relatedWeight;
      double category = anchor.categoryId().equals(candidate.categoryId()) ? 3.0 * relatedWeight : 0;
      double brand = anchor.brand().equalsIgnoreCase(candidate.brand()) ? 2.0 * relatedWeight : 0;
      double price = category > 0 ? priceCloseness(anchor.price(), candidate.price()) * relatedWeight : 0;
      total += bought + category + brand + price;
      if (bought > best) {
        best = bought;
        reason = "BOUGHT_TOGETHER";
      }
      if (category + price > best) {
        best = category + price;
        reason = "SIMILAR_CATEGORY";
      }
      if (brand > best) {
        best = brand;
        reason = "SAME_BRAND";
      }
    }
    double interest = 0;
    if (context.preferredCategoryIds().contains(candidate.categoryId())) interest += 2.5;
    if (context.preferredBrands().contains(candidate.brand().toLowerCase(Locale.ROOT)))
      interest += 1.5;
    if (anchor != null || context.placement() == RecommendationPlacement.PERSONALIZED)
      interest *= 2.0 * personalization;
    total += interest;
    if (interest > best) reason = "MATCHES_INTEREST";
    if (recent.contains(candidate.productId())) total -= 0.5;
    return new Scored(candidate.productId(), total, reason);
  }

  /**
   * Trả điểm 0–1, càng gần giá sản phẩm gốc càng cao.
   */
  private static double priceCloseness(BigDecimal anchor, BigDecimal other) {
    if (anchor.signum() <= 0) return 0;
    double distance =
        other.subtract(anchor).abs().divide(anchor, 4, RoundingMode.HALF_UP).doubleValue();
    return Math.max(0, 1 - distance);
  }
}

package group3.presentation.http.catalog;

import group3.application.catalog.CatalogDirectory.Branch;
import group3.application.catalog.CatalogQuery;
import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.domain.catalog.ProductSort;
import group3.domain.recommendation.RecommendationPlacement;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.CatalogPageResponse;
import group3.presentation.contract.catalog.CategoryResponse;
import group3.presentation.contract.common.PageResponse;
import group3.presentation.contract.recommendation.RecommendationResponse;
import group3.shared.money.Money;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API công khai cho catalog: tìm kiếm, lọc, sắp xếp và phân trang sản phẩm đang bán, xem chi tiết, danh
 * mục, sản phẩm tương tự và sản phẩm liên quan.
 */
@RestController
@RequestMapping("/api/v1/catalog")
public final class CatalogController {
  // Dịch vụ tra cứu danh mục và sản phẩm.
  private final CatalogService catalog;
  // Dịch vụ gợi ý sản phẩm liên quan có phương án dự phòng.
  private final RecommendationService recommendations;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public CatalogController(CatalogService catalog, RecommendationService recommendations) {
    this.catalog = catalog;
    this.recommendations = recommendations;
  }

  /**
   * Đọc tham số tìm kiếm/lọc/sắp xếp/phân trang, gọi dịch vụ và ánh xạ sản phẩm thành dữ liệu tóm tắt.
   */
  @GetMapping("/articles")
  public CatalogPageResponse list(
      @RequestParam(defaultValue = "20") int limit,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String dept,
      @RequestParam(required = false) String index,
      @RequestParam(required = false) String group,
      @RequestParam(required = false) String style,
      @RequestParam(required = false) String pattern,
      @RequestParam(name = "q", required = false) String keyword,
      @RequestParam(required = false) String brand,
      @RequestParam(name = "min_price", required = false) BigDecimal minPrice,
      @RequestParam(name = "max_price", required = false) BigDecimal maxPrice,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String color,
      @RequestParam(required = false) ProductSort sort) {
    var query =
        new CatalogQuery(
            keyword, category, brand, money(minPrice), money(maxPrice), size, color, sort);
    var branch = new Branch(dept, index, group, style, pattern);
    var result = catalog.page(query, cursor, limit, catalog.directory().select(branch));
    return new CatalogPageResponse(
        result.items().stream().map(ArticleSummaryResponse::of).toList(),
        result.nextCursor(),
        result.catalogRevision());
  }

  /**
   * Đọc ID trên URL và trả DTO chi tiết sản phẩm đang bán.
   */
  @GetMapping("/articles/{id}")
  public ArticleDetailResponse details(@PathVariable String id) {
    return ArticleDetailResponse.of(catalog.viewProductDetails(id));
  }

  /**
   * Trả tối đa 4 sản phẩm cùng danh mục, giá gần sản phẩm đang xem.
   */
  @GetMapping("/articles/{id}/similar")
  public PageResponse<ArticleSummaryResponse> similar(@PathVariable String id) {
    return new PageResponse<>(
        catalog.viewSimilarProducts(id).stream().map(ArticleSummaryResponse::of).toList(), null);
  }

  /**
   * Trả sản phẩm liên quan từ thành phần gợi ý, có phương án dự phòng khi thành phần lỗi.
   */
  @GetMapping("/articles/{id}/related")
  public RecommendationResponse related(
      @PathVariable String id, @RequestParam(defaultValue = "8") int limit) {
    return RecommendationResponse.of(
        recommendations.recommend(RecommendationPlacement.RELATED, id, limit));
  }

  /**
   * Trả toàn bộ danh mục.
   */
  @GetMapping("/categories")
  public PageResponse<CategoryResponse> categories() {
    return new PageResponse<>(
        catalog.getCategories().stream().map(CategoryResponse::of).toList(), null);
  }

  /**
   * Chuyển số tiền VND tùy chọn sang Money; Money kiểm tra số âm và số chữ số thập phân.
   */
  private static Money money(BigDecimal amount) {
    return amount == null ? null : new Money(amount, "VND");
  }
}

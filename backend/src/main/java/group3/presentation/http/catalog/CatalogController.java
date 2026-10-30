package group3.presentation.http.catalog;

import group3.application.catalog.CatalogService;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.CatalogPageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API công khai cho danh sách sản phẩm có phân trang và chi tiết sản phẩm đang bán.
 */
@RestController
@RequestMapping("/api/v1/catalog/articles")
public final class CatalogController {
  // Dịch vụ tra cứu danh mục và sản phẩm.
  private final CatalogService catalog;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public CatalogController(CatalogService catalog) {
    this.catalog = catalog;
  }

  /**
   * Đọc tham số phân trang/lọc danh mục, gọi dịch vụ và ánh xạ sản phẩm thành dữ liệu tóm tắt.
   */
  @GetMapping
  public CatalogPageResponse list(
      @RequestParam(defaultValue = "20") int limit,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false) String category) {
    var result = catalog.page(cursor, limit, category);
    return new CatalogPageResponse(
        result.items().stream().map(ArticleSummaryResponse::of).toList(),
        result.nextCursor(),
        result.catalogRevision());
  }

  /**
   * Đọc ID trên URL và trả DTO chi tiết sản phẩm đang bán.
   */
  @GetMapping("/{id}")
  public ArticleDetailResponse details(@PathVariable String id) {
    return ArticleDetailResponse.of(catalog.viewProductDetails(id));
  }
}

package group3.presentation.http.catalog;

import group3.application.catalog.CatalogService;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.CatalogPageResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/catalog/articles")
public final class CatalogController {
  private final CatalogService catalog;

  public CatalogController(CatalogService catalog) {
    this.catalog = catalog;
  }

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

  @GetMapping("/{id}")
  public ArticleDetailResponse details(@PathVariable String id) {
    return ArticleDetailResponse.of(catalog.viewProductDetails(id));
  }
}

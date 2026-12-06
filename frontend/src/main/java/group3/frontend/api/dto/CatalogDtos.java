package group3.frontend.api.dto;

import java.math.BigDecimal;
import java.util.List;

public final class CatalogDtos {
  private CatalogDtos() {}

  public record CatalogFilter(
      String query,
      String categoryId,
      String brand,
      BigDecimal minPrice,
      BigDecimal maxPrice,
      String size,
      String color,
      String sort) {
    public static CatalogFilter empty() {
      return new CatalogFilter("", null, null, null, null, null, null, null);
    }

    public static CatalogFilter forQuery(String query) {
      return new CatalogFilter(query, null, null, null, null, null, null, null);
    }

    public boolean hasActiveFilters() {
      return (categoryId != null && !categoryId.isBlank())
          || (brand != null && !brand.isBlank())
          || minPrice != null
          || maxPrice != null
          || (size != null && !size.isBlank())
          || (color != null && !color.isBlank())
          || (sort != null && !sort.isBlank());
    }
  }

  public record ArticleSummary(
      String articleId,
      String title,
      String imageUrl,
      Money price,
      String priceKind,
      String availability,
      boolean purchasable) {}

  public record ArticlePage(List<ArticleSummary> items, String nextCursor) {}

  public record CatalogPage(
      List<ArticleSummary> items, String nextCursor, String catalogRevision) {}

  public record Category(String categoryId, String name) {
    @Override
    public String toString() {
      return name == null ? "" : name;
    }
  }

  public record CategoryPage(List<Category> items, String nextCursor) {}

  public record Sku(
      String skuId,
      String size,
      String color,
      Money price,
      String availability,
      int availableQuantity) {}

  public record ArticleDetail(
      String articleId,
      String title,
      String description,
      String imageUrl,
      Money price,
      String availability,
      boolean purchasable,
      List<Sku> skus,
      String brand,
      Category category,
      List<String> images) {}

  public record RecommendationItem(ArticleSummary article, String reasonCode) {}

  public record Recommendations(
      String requestId,
      String placement,
      String modelVersion,
      boolean fallback,
      String fallbackReason,
      List<RecommendationItem> items) {}
}

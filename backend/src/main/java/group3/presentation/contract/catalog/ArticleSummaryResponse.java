package group3.presentation.contract.catalog;

import group3.domain.catalog.Product;
import group3.presentation.contract.common.MoneyResponse;

public record ArticleSummaryResponse(
    String articleId,
    String title,
    String imageUrl,
    MoneyResponse price,
    String priceKind,
    String availability,
    boolean purchasable) {
  public static ArticleSummaryResponse of(Product p) {
    boolean available = p.isOnSale() && p.getTotalStock() > 0;
    return new ArticleSummaryResponse(
        p.getId(),
        p.getName(),
        p.getMainImage(),
        MoneyResponse.of(p.getPrice()),
        "FROM",
        available ? "IN_STOCK" : "OUT_OF_STOCK",
        available);
  }
}

package group3.presentation.contract.catalog;

import group3.domain.catalog.Product;
import group3.presentation.contract.common.MoneyResponse;
import java.util.List;

public record ArticleDetailResponse(
    String articleId,
    String title,
    String description,
    String imageUrl,
    MoneyResponse price,
    String availability,
    boolean purchasable,
    List<SkuResponse> skus) {
  public static ArticleDetailResponse of(Product p) {
    return new ArticleDetailResponse(
        p.getId(),
        p.getName(),
        p.getDescription(),
        p.getMainImage(),
        MoneyResponse.of(p.getPrice()),
        p.getTotalStock() > 0 ? "IN_STOCK" : "OUT_OF_STOCK",
        p.isOnSale() && p.getTotalStock() > 0,
        p.getVariants().stream()
            .map(
                v ->
                    new SkuResponse(
                        v.getId(),
                        v.getSize(),
                        v.getColor(),
                        MoneyResponse.of(p.getPrice()),
                        v.isInStock() ? "IN_STOCK" : "OUT_OF_STOCK",
                        v.getStock()))
            .toList());
  }
}

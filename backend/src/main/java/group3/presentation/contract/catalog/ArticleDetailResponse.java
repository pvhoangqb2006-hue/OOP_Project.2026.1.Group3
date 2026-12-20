package group3.presentation.contract.catalog;

import group3.domain.catalog.Product;
import group3.presentation.contract.common.MoneyResponse;
import java.util.List;
import tools.jackson.databind.annotation.JsonSerialize;

/**
 * Dữ liệu chi tiết sản phẩm, gồm mô tả, thương hiệu, danh mục, ảnh, giá, khả năng mua và danh sách các SKU.
 *
 * @param articleId ID sản phẩm.
 * @param title Tên sản phẩm.
 * @param description Mô tả sản phẩm.
 * @param imageUrl URL ảnh chính, có thể null nếu chưa có ảnh.
 * @param price Giá bán.
 * @param availability Trạng thái còn hàng để hiển thị.
 * @param purchasable Có thể mua theo trạng thái và tồn kho hiện tại hay không.
 * @param skus Các biến thể bán hàng.
 * @param brand Thương hiệu.
 * @param category Danh mục của sản phẩm.
 * @param images Toàn bộ URL ảnh, ảnh đầu tiên là ảnh chính.
 */
public record ArticleDetailResponse(
    String articleId,
    String title,
    String description,
    @JsonSerialize(converter = CatalogImageUrl.class) String imageUrl,
    MoneyResponse price,
    String availability,
    boolean purchasable,
    List<SkuResponse> skus,
    String brand,
    CategoryResponse category,
    @JsonSerialize(contentConverter = CatalogImageUrl.class) List<String> images) {
  /**
   * Ánh xạ sản phẩm và từng SKU, suy ra còn hàng và khả năng mua từ trạng thái/tồn kho.
   */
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
            .toList(),
        p.getBrand(),
        CategoryResponse.of(p.getCategory()),
        p.getImages());
  }
}

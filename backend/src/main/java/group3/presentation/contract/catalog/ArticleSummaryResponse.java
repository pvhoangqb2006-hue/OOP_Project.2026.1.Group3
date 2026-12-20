package group3.presentation.contract.catalog;

import group3.domain.catalog.Product;
import group3.presentation.contract.common.MoneyResponse;
import tools.jackson.databind.annotation.JsonSerialize;

/**
 * Dữ liệu tóm tắt sản phẩm để hiển thị trong danh sách; gồm giá, ảnh và trạng thái có thể mua.
 *
 * @param articleId ID sản phẩm.
 * @param title Tên sản phẩm.
 * @param imageUrl URL ảnh chính, có thể null nếu chưa có ảnh.
 * @param price Giá bán.
 * @param priceKind Kiểu hiển thị giá, hiện dùng FROM.
 * @param availability Trạng thái còn hàng để hiển thị.
 * @param purchasable Có thể mua theo trạng thái và tồn kho hiện tại hay không.
 */
public record ArticleSummaryResponse(
    String articleId,
    String title,
    @JsonSerialize(converter = CatalogImageUrl.class) String imageUrl,
    MoneyResponse price,
    String priceKind,
    String availability,
    boolean purchasable) {
  /**
   * Ánh xạ sản phẩm thành thẻ tóm tắt; chỉ có thể mua khi đang bán và còn hàng.
   */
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

package group3.presentation.contract.catalog;

import group3.domain.catalog.Product;
import group3.domain.catalog.ProductStatus;
import group3.presentation.contract.common.MoneyResponse;
import java.util.List;

/**
 * Dữ liệu sản phẩm cho màn hình quản trị: hiển thị cả sản phẩm chờ duyệt, bị từ chối hoặc đã gỡ cùng tồn kho,
 * số đã bán và revision.
 *
 * @param articleId ID sản phẩm.
 * @param title Tên sản phẩm.
 * @param description Mô tả.
 * @param brand Thương hiệu.
 * @param category Danh mục.
 * @param price Giá bán hiện tại.
 * @param status Trạng thái sản phẩm.
 * @param totalStock Tổng tồn kho các SKU.
 * @param soldCount Số lượng đã bán.
 * @param revision Phiên bản dữ liệu của sản phẩm.
 * @param images Các URL ảnh.
 * @param skus Các SKU kèm tồn kho.
 */
public record AdminProductResponse(
    String articleId,
    String title,
    String description,
    String brand,
    CategoryResponse category,
    MoneyResponse price,
    ProductStatus status,
    int totalStock,
    int soldCount,
    String revision,
    List<String> images,
    List<SkuResponse> skus) {
  /**
   * Ánh xạ sản phẩm ở mọi trạng thái sang dữ liệu quản trị.
   */
  public static AdminProductResponse of(Product p) {
    return new AdminProductResponse(
        p.getId(),
        p.getName(),
        p.getDescription(),
        p.getBrand(),
        CategoryResponse.of(p.getCategory()),
        MoneyResponse.of(p.getPrice()),
        p.getStatus(),
        p.getTotalStock(),
        p.getSoldCount(),
        "" + p.getRevision(),
        p.getImages(),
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

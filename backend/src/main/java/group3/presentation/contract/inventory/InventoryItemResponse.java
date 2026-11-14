package group3.presentation.contract.inventory;

import group3.domain.catalog.ProductVariant;

/**
 * Dữ liệu tồn kho của một SKU cho màn hình kho.
 *
 * @param skuId ID biến thể.
 * @param articleId ID sản phẩm.
 * @param title Tên sản phẩm.
 * @param size Kích cỡ.
 * @param color Màu.
 * @param stock Số tồn hiện tại.
 * @param revision Phiên bản tồn kho dùng để phát hiện thay đổi.
 */
public record InventoryItemResponse(
    String skuId, String articleId, String title, String size, String color, int stock, String revision) {
  /**
   * Ánh xạ biến thể sang dữ liệu tồn kho.
   */
  public static InventoryItemResponse of(ProductVariant v) {
    return new InventoryItemResponse(
        v.getId(),
        v.getProduct().getId(),
        v.getProduct().getName(),
        v.getSize(),
        v.getColor(),
        v.getStock(),
        "" + v.getRevision());
  }
}

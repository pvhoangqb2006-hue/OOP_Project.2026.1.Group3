package group3.presentation.contract.catalog;

/**
 * Dữ liệu JSON đề xuất sửa thông tin sản phẩm đang bán.
 *
 * @param name Tên mới.
 * @param description Mô tả mới.
 * @param brand Thương hiệu mới.
 * @param categoryId ID danh mục mới.
 */
public record UpdateProductRequest(String name, String description, String brand, String categoryId) {}

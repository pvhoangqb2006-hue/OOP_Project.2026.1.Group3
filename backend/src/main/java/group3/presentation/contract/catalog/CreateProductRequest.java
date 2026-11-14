package group3.presentation.contract.catalog;

import java.math.BigDecimal;
import java.util.List;

/**
 * Dữ liệu JSON nhân viên đề xuất sản phẩm mới; mỗi tổ hợp kích cỡ/màu tạo một SKU với cùng số tồn ban đầu.
 *
 * @param name Tên sản phẩm.
 * @param description Mô tả.
 * @param brand Thương hiệu.
 * @param categoryId ID danh mục.
 * @param price Giá bán VND.
 * @param sizes Các kích cỡ.
 * @param colors Các màu.
 * @param stockPerVariant Số tồn ban đầu của mỗi SKU.
 */
public record CreateProductRequest(
    String name,
    String description,
    String brand,
    String categoryId,
    BigDecimal price,
    List<String> sizes,
    List<String> colors,
    int stockPerVariant) {}

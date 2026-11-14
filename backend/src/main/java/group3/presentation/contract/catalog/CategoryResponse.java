package group3.presentation.contract.catalog;

import group3.domain.catalog.Category;

/**
 * Dữ liệu danh mục trả qua API.
 *
 * @param categoryId ID danh mục.
 * @param name Tên danh mục.
 */
public record CategoryResponse(String categoryId, String name) {
  /**
   * Chuyển danh mục nghiệp vụ sang DTO.
   */
  public static CategoryResponse of(Category c) {
    return new CategoryResponse(c.getId(), c.getName());
  }
}

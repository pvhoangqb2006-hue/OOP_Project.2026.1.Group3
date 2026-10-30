package group3.presentation.contract.catalog;

/**
 * Một trang danh mục gồm các sản phẩm, con trỏ trang tiếp theo và phiên bản danh mục; con trỏ null khi hết
 * trang.
 *
 * @param items Các phần tử của trang kết quả.
 * @param nextCursor Con trỏ trang tiếp theo, null nếu không có.
 * @param catalogRevision Phiên bản danh mục dùng khi phân trang.
 */
public record CatalogPageResponse(
    java.util.List<ArticleSummaryResponse> items, String nextCursor, String catalogRevision) {}

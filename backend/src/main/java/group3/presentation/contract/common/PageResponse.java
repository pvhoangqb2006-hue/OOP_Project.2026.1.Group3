package group3.presentation.contract.common;

import java.util.List;

/**
 * Cấu trúc trang kết quả tổng quát, gồm danh sách phần tử và con trỏ trang tiếp theo nếu có.
 *
 * @param items Các phần tử của trang kết quả.
 * @param nextCursor Con trỏ trang tiếp theo, null nếu không có.
 */
public record PageResponse<T>(List<T> items, String nextCursor) {}

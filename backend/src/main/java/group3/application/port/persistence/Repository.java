package group3.application.port.persistence;

import group3.domain.common.BaseEntity;
import group3.shared.exception.NotFoundException;
import java.util.List;
import java.util.Optional;

/**
 * Hợp đồng lưu trữ thực thể trong bản chụp giao dịch hiện tại. Phân biệt thêm mới với cập nhật; cách lưu trữ
 * cụ thể nằm ở tầng infrastructure.
 */
public interface Repository<T extends BaseEntity> {
  /**
   * Thêm mới thực thể; báo xung đột nếu ID đã tồn tại.
   */
  void insert(T item);

  /**
   * Cập nhật thực thể đã tồn tại; không thay thế thao tác thêm mới.
   */
  void save(T item);

  /**
   * Tìm thực thể theo ID và dùng Optional để biểu diễn trường hợp không có.
   */
  Optional<T> findById(String id);

  /**
   * Lấy tất cả thực thể trong bảng ở giao dịch hiện tại.
   */
  List<T> findAll();

  /**
   * Xóa thực thể khỏi bảng lưu trữ.
   */
  void delete(T item);

  /**
   * Lấy theo ID hoặc ném NotFoundException nếu không tồn tại.
   */
  default T getById(String id) {
    return findById(id).orElseThrow(() -> new NotFoundException("RESOURCE_NOT_FOUND"));
  }
}

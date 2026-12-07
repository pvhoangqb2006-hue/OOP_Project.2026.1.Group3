package group3.infrastructure.persistence.snapshot;

import group3.application.port.persistence.Repository;
import group3.domain.common.BaseEntity;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.validation.Guard;
import java.util.List;
import java.util.Optional;

/**
 * Repository lưu thực thể trong các bảng của SnapshotUnitOfWork. Mọi truy cập phải nằm trong giao dịch;
 * ghi yêu cầu phạm vi có quyền ghi.
 */
public class SnapshotRepository<T extends BaseEntity> implements Repository<T> {
  // Bộ điều phối giao dịch và tạo bản chụp dữ liệu.
  private final SnapshotUnitOfWork transactions;
  // Tên bảng dữ liệu mà repository này quản lý.
  private final String name;

  /**
   * Gắn repository với bộ giao dịch và tên bảng tương ứng.
   */
  public SnapshotRepository(SnapshotUnitOfWork transactions, String name) {
    this.transactions = transactions;
    this.name = name;
  }

  /**
   * Thêm vào bảng của giao dịch ghi, báo xung đột nếu ID đã có.
   */
  @Override
  public void insert(T item) {
    Guard.notNull(item, "Entity");
    if (transactions.table(name, true).putIfAbsent(item.getId(), item) != null)
      throw new ConflictException("DUPLICATE_ID");
  }

  /**
   * Thay thực thể trong bảng ghi sau khi xác nhận ID tồn tại.
   */
  @Override
  public void save(T item) {
    Guard.notNull(item, "Entity");
    if (!transactions.table(name, true).containsKey(item.getId()))
      throw new NotFoundException("RESOURCE_NOT_FOUND");
    transactions.table(name, true).put(item.getId(), item);
  }

  /**
   * Đọc theo ID trong bản chụp giao dịch và trả Optional.
   */
  @Override
  @SuppressWarnings("unchecked")
  public Optional<T> findById(String id) {
    var table = transactions.table(name, false);
    return id == null ? Optional.empty() : Optional.ofNullable((T) table.get(id));
  }

  /**
   * Lấy danh sách các thực thể thuộc bảng của giao dịch hiện tại.
   */
  @Override
  @SuppressWarnings("unchecked")
  public List<T> findAll() {
    return transactions.table(name, false).values().stream().map(value -> (T) value).toList();
  }

  /**
   * Xóa thực thể theo ID trong phạm vi giao dịch ghi.
   */
  @Override
  public void delete(T item) {
    transactions.table(name, true).remove(item.getId());
  }
}

package group3.domain.common;

import group3.shared.validation.Guard;
import java.io.Serializable;
import java.util.UUID;

/**
 * Lớp cha của các thực thể có định danh. Hỗ trợ Serializable để bộ lưu trữ demo sao chép đồ thị đối tượng và
 * so sánh thực thể theo lớp cùng ID.
 */
public abstract class BaseEntity implements Serializable {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Định danh của thực thể.
  private final String id;

  /**
   * Tạo ID UUID mới hoặc gán ID được cung cấp sau khi kiểm tra không rỗng.
   */
  protected BaseEntity() {
    this(UUID.randomUUID().toString());
  }

  /**
   * Tạo ID UUID mới hoặc gán ID được cung cấp sau khi kiểm tra không rỗng.
   */
  protected BaseEntity(String id) {
    this.id = Guard.notBlank(id, "ID");
  }

  /**
   * Trả ID của thực thể.
   */
  public final String getId() {
    return id;
  }

  /**
   * Hai thực thể bằng nhau khi cùng lớp cụ thể và cùng ID, hoặc là cùng một đối tượng.
   */
  @Override
  public final boolean equals(Object other) {
    return this == other
        || other != null && getClass() == other.getClass() && id.equals(((BaseEntity) other).id);
  }

  /**
   * Tính mã băm theo ID, nhất quán với quy tắc equals().
   */
  @Override
  public final int hashCode() {
    return id.hashCode();
  }
}

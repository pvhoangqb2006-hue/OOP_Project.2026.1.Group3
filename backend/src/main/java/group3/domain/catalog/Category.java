package group3.domain.catalog;

import group3.domain.common.BaseEntity;
import group3.shared.validation.Guard;

/**
 * Thực thể danh mục dùng để nhóm sản phẩm; tên được kiểm tra không rỗng khi tạo và đổi tên.
 */
public class Category extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Tên danh mục hoặc sản phẩm.
  private String name;

  /**
   * Tạo danh mục với tên không rỗng.
   */
  public Category(String name) {
    super();
    this.name = Guard.notBlank(name, "Tên danh mục");
  }

  public Category(String id, String name) {
    super(id);
    this.name = Guard.notBlank(name, "Tên danh mục");
  }

  /**
   * Trả tên.
   */
  public String getName() {
    return name;
  }

  /**
   * Kiểm tra tên danh mục không rỗng rồi đổi tên.
   */
  public void rename(String name) {
    this.name = Guard.notBlank(name, "Tên danh mục");
  }

  /**
   * Trả chuỗi mô tả đối tượng để hiển thị.
   */
  @Override
  public String toString() {
    return name;
  }
}

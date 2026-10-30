package group3.application.catalog;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Staff;
import group3.domain.approval.ChangeRequest;
import group3.domain.catalog.Category;
import group3.domain.catalog.PriceChangeRequest;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductChangeRequest;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.util.List;

/**
 * Dịch vụ nhân viên quản lý danh mục, ảnh và lập yêu cầu thay đổi sản phẩm/giá. Các yêu cầu chỉ được áp dụng
 * qua quy trình phê duyệt.
 */
public final class ProductManagementService {
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Repository lưu danh mục.
  private final Repository<Category> categories;
  // Repository lưu yêu cầu thay đổi cần phê duyệt.
  private final Repository<ChangeRequest> requests;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public ProductManagementService(
      Repository<Product> products,
      Repository<Category> categories,
      Repository<ChangeRequest> requests,
      UnitOfWork tx,
      AccessPolicy access) {
    this.products = products;
    this.categories = categories;
    this.requests = requests;
    this.tx = tx;
    this.access = access;
  }

  /**
   * Tạo sản phẩm chờ duyệt với mọi tổ hợp kích cỡ/màu rồi lưu cùng yêu cầu thêm mới.
   */
  public ProductChangeRequest addProduct(
      String name,
      String description,
      String brand,
      String categoryId,
      Money price,
      List<String> sizes,
      List<String> colors,
      int stock) {
    return tx.write(
        () -> {
          Staff staff = access.staff();
          Guard.notNull(sizes, "Sizes");
          Guard.notNull(colors, "Colors");
          Product product =
              new Product(name, description, brand, categories.getById(categoryId), price);
          for (String size : sizes)
            for (String color : colors) product.addVariant(size, color, stock);
          ProductChangeRequest request = ProductChangeRequest.add(staff, product);
          products.insert(product);
          requests.insert(request);
          return request;
        });
  }

  /**
   * Lập yêu cầu sửa thông tin sản phẩm để quản lý duyệt.
   */
  public ProductChangeRequest updateProduct(
      String id, String name, String description, String brand, String categoryId) {
    return tx.write(
        () -> {
          ProductChangeRequest request =
              ProductChangeRequest.update(
                  access.staff(),
                  products.getById(id),
                  name,
                  description,
                  brand,
                  categories.getById(categoryId));
          requests.insert(request);
          return request;
        });
  }

  /**
   * Lập yêu cầu gỡ sản phẩm để quản lý duyệt.
   */
  public ProductChangeRequest removeProduct(String id) {
    return tx.write(
        () -> {
          ProductChangeRequest request =
              ProductChangeRequest.remove(access.staff(), products.getById(id));
          requests.insert(request);
          return request;
        });
  }

  /**
   * Lập yêu cầu đổi giá, lưu giá cũ và revision để kiểm tra khi duyệt.
   */
  public PriceChangeRequest managePrice(String id, Money price) {
    return tx.write(
        () -> {
          PriceChangeRequest request =
              new PriceChangeRequest(access.staff(), products.getById(id), price);
          requests.insert(request);
          return request;
        });
  }

  /**
   * Cho nhân viên thêm ảnh hợp lệ vào sản phẩm và lưu thay đổi.
   */
  public void addProductImage(String id, String url) {
    tx.run(
        () -> {
          access.staff();
          Product p = products.getById(id);
          p.addImage(url);
          products.save(p);
        });
  }

  /**
   * Cho nhân viên xóa ảnh sản phẩm và lưu thay đổi.
   */
  public void removeProductImage(String id, String url) {
    tx.run(
        () -> {
          access.staff();
          Product p = products.getById(id);
          p.removeImage(url);
          products.save(p);
        });
  }

  /**
   * Tạo danh mục nếu tên chưa trùng, yêu cầu quyền nhân viên.
   */
  public Category addCategory(String name) {
    return tx.write(
        () -> {
          access.staff();
          uniqueName(name, null);
          Category category = new Category(name);
          categories.insert(category);
          return category;
        });
  }

  /**
   * Đổi tên danh mục sau khi loại chính danh mục đó khỏi kiểm tra trùng tên.
   */
  public void renameCategory(String id, String name) {
    tx.run(
        () -> {
          access.staff();
          Category category = categories.getById(id);
          uniqueName(name, id);
          category.rename(name);
          categories.save(category);
        });
  }

  /**
   * Chỉ xóa danh mục chưa được bất kỳ sản phẩm nào sử dụng.
   */
  public void deleteCategory(String id) {
    tx.run(
        () -> {
          access.staff();
          Category category = categories.getById(id);
          if (products.findAll().stream().anyMatch(p -> p.getCategory().equals(category)))
            throw new BusinessRuleException("CATEGORY_IN_USE");
          categories.delete(category);
        });
  }

  /**
   * Kiểm tra tên không rỗng và không trùng không phân biệt hoa/thường, có thể bỏ qua một ID.
   */
  private void uniqueName(String name, String excludedId) {
    String normalized = Guard.notBlank(name, "Category");
    if (categories.findAll().stream()
        .anyMatch(c -> !c.getId().equals(excludedId) && c.getName().equalsIgnoreCase(normalized)))
      throw new ConflictException("CATEGORY_EXISTS");
  }
}

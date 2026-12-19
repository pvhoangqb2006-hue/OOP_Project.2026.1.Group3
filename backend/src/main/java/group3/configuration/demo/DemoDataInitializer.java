package group3.configuration.demo;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.security.CredentialHasher;
import group3.domain.account.Manager;
import group3.domain.account.User;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductChangeRequest;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Tạo dữ liệu mẫu khi bật profile demo và fashion.demo.seed=true. Thông tin đăng nhập quản lý lấy từ môi
 * trường; khởi tạo không tự đăng nhập.
 */
@Component
@Profile({"demo", "postgres"})
@ConditionalOnProperty(name = "fashion.demo.seed", havingValue = "true")
public final class DemoDataInitializer implements ApplicationRunner {
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Repository lưu tài khoản.
  private final Repository<User> users;
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Repository lưu danh mục.
  private final Repository<Category> categories;
  // Bộ băm mật khẩu cho dữ liệu mẫu.
  private final CredentialHasher hasher;
  // Nguồn cấu hình, gồm thông tin tài khoản quản lý mẫu.
  private final Environment environment;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public DemoDataInitializer(
      UnitOfWork tx,
      Repository<User> users,
      Repository<Product> products,
      Repository<Category> categories,
      CredentialHasher hasher,
      Environment environment) {
    this.tx = tx;
    this.users = users;
    this.products = products;
    this.categories = categories;
    this.hasher = hasher;
    this.environment = environment;
  }

  /**
   * Đọc thông tin quản lý từ môi trường, băm mật khẩu rồi tạo quản lý, danh mục và sản phẩm mẫu đã duyệt
   * trong một giao dịch.
   */  @Override

  public void run(ApplicationArguments arguments) {
    String email = Guard.email(environment.getRequiredProperty("fashion.demo.admin-email"));
    boolean postgres = environment.acceptsProfiles(Profiles.of("postgres"));

    String password = environment.getRequiredProperty("fashion.demo.admin-password");

    String encoded = hasher.encode(Guard.password(password));

    tx.run(
        () -> {
          var existing = users.findAll().stream().filter(u -> u.getEmail().equals(email)).findFirst();
          if (existing.isPresent()) {
            if (postgres && existing.get() instanceof Manager) return;
            throw new ConflictException("DEMO_ALREADY_INITIALIZED");
          }

          Manager manager = new Manager(email, encoded, "Demo manager", "0901000001", "Manager");

          users.insert(manager);
          if (postgres || environment.containsProperty("fashion.demo.dataset")) return;

          Category category = new Category("Demo shirts");

          categories.insert(category);

          Product product =
              new Product(
                  "Demo cotton shirt",
                  "Synthetic catalog fixture",
                  "Demo",
                  category,
                  Money.of(149000));

          product.addVariant("M", "Black", 20);

          product.addVariant("L", "White", 20);

          ProductChangeRequest.add(manager, product).approve(manager);
          
          products.insert(product);
        });
  }
}

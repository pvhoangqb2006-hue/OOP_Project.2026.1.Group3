package group3.configuration.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import group3.application.port.persistence.Repository;
import group3.application.port.security.AccountCredentials;
import group3.domain.account.User;
import group3.domain.approval.ChangeRequest;
import group3.domain.cart.PriceQuote;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.idempotency.OperationReceipt;
import group3.domain.order.Order;
import group3.domain.profile.VisitorProfile;
import group3.domain.promotion.Voucher;
import group3.domain.recommendation.RecommendationRecord;
import group3.domain.refund.RefundRequest;
import group3.domain.tracking.BehaviorProfile;
import group3.domain.tracking.InteractionEvent;
import group3.domain.wishlist.Wishlist;
import group3.infrastructure.persistence.memory.InMemoryUnitOfWork;
import group3.infrastructure.persistence.postgres.PostgresEventRepository;
import group3.infrastructure.persistence.postgres.PostgresRecommendationRepository;
import group3.infrastructure.persistence.postgres.PostgresBehaviorRepository;
import group3.infrastructure.persistence.postgres.PostgresUnitOfWork;
import group3.infrastructure.persistence.snapshot.SnapshotRepository;
import group3.infrastructure.persistence.snapshot.SnapshotUnitOfWork;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Đăng ký bộ giao dịch theo profile và dùng chung các repository cho đồ thị thực thể.
 */
@Configuration
@Profile({"demo", "postgres"})
public class PersistenceConfiguration {
  /**
   * Đăng ký bộ giao dịch trong bộ nhớ dùng chung.
   */
  @Bean
  @Profile("demo & !postgres")
  SnapshotUnitOfWork inMemoryUnitOfWork() {
    return new InMemoryUnitOfWork();
  }

  @Bean
  @Profile("postgres")
  HikariDataSource postgresDataSource(
      @Value("${DB_URL}") String url,
      @Value("${DB_USER}") String username,
      @Value("${DB_PASSWORD:}") String password) {
    var config = new HikariConfig();
    config.setJdbcUrl(url);
    config.setUsername(username);
    config.setPassword(password);
    config.setMinimumIdle(1);
    return new HikariDataSource(config);
  }

  @Bean
  @Profile("postgres")
  PostgresUnitOfWork postgresUnitOfWork(DataSource dataSource) {
    return new PostgresUnitOfWork(dataSource);
  }

  @Bean
  @Profile("demo & !postgres")
  AccountCredentials demoCredentials(Repository<User> users, SnapshotUnitOfWork tx) {
    return email -> tx.read(() -> users.findAll().stream()
        .filter(user -> user.getEmail().equals(email))
        .map(user -> new AccountCredentials.Entry(
            user.getId(), user.getPasswordHash(), user.getRole(), user.isActive()))
        .findFirst());
  }

  /**
   * Đăng ký repository cho nhóm users.
   */
  @Bean
  Repository<User> users(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "users");
  }

  /**
   * Đăng ký repository cho nhóm products.
   */
  @Bean
  Repository<Product> products(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "products");
  }

  /**
   * Đăng ký repository cho nhóm categories.
   */
  @Bean
  Repository<Category> categories(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "categories");
  }

  /**
   * Đăng ký repository cho nhóm orders.
   */
  @Bean
  Repository<Order> orders(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "orders");
  }

  /**
   * Đăng ký repository cho nhóm vouchers.
   */
  @Bean
  Repository<Voucher> vouchers(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "vouchers");
  }

  /**
   * Đăng ký repository cho nhóm changes.
   */
  @Bean
  Repository<ChangeRequest> changes(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "changes");
  }

  /**
   * Đăng ký repository cho nhóm refunds.
   */
  @Bean
  Repository<RefundRequest> refunds(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "refunds");
  }

  /**
   * Đăng ký repository cho nhóm quotes.
   */
  @Bean
  Repository<PriceQuote> quotes(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "quotes");
  }

  /**
   * Đăng ký repository cho nhóm receipts.
   */
  @Bean
  Repository<OperationReceipt> receipts(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "receipts");
  }

  /**
   * Đăng ký repository cho nhóm profiles (hồ sơ ẩn danh).
   */
  @Bean
  Repository<VisitorProfile> profiles(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "profiles");
  }

  /**
   * Đăng ký repository cho nhóm wishlists.
   */
  @Bean
  Repository<Wishlist> wishlists(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "wishlists");
  }

  /**
   * Đăng ký repository cho nhóm events (sự kiện hành vi).
   */
  @Bean
  @Profile("demo & !postgres")
  Repository<InteractionEvent> demoEvents(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "events");
  }

  @Bean
  @Profile("postgres")
  Repository<InteractionEvent> postgresEvents(PostgresUnitOfWork tx) {
    return new PostgresEventRepository(tx);
  }

  /**
   * Đăng ký repository cho nhóm behaviors (hồ sơ hành vi).
   */
  @Bean
  @Profile("demo & !postgres")
  Repository<BehaviorProfile> behaviors(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "behaviors");
  }

  @Bean
  @Profile("postgres")
  Repository<BehaviorProfile> postgresBehaviors(PostgresUnitOfWork tx) {
    return new PostgresBehaviorRepository(tx);
  }

  /**
   * Đăng ký repository cho nhóm recommendations (bản ghi các lượt gợi ý).
   */
  @Bean
  @Profile("demo & !postgres")
  Repository<RecommendationRecord> recommendations(SnapshotUnitOfWork tx) {
    return new SnapshotRepository<>(tx, "recommendations");
  }

  @Bean
  @Profile("postgres")
  Repository<RecommendationRecord> postgresRecommendations(PostgresUnitOfWork tx) {
    return new PostgresRecommendationRepository(tx);
  }
}

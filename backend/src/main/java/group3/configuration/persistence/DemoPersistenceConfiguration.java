package group3.configuration.persistence;

import group3.application.port.persistence.Repository;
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
import group3.infrastructure.persistence.memory.InMemoryRepository;
import group3.infrastructure.persistence.memory.InMemoryUnitOfWork;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Đăng ký bộ giao dịch và các repository trong bộ nhớ cho profile demo; mỗi loại thực thể dùng một bảng
 * riêng.
 */
@Configuration
@Profile("demo")
public class DemoPersistenceConfiguration {
  /**
   * Đăng ký bộ giao dịch trong bộ nhớ dùng chung.
   */
  @Bean
  InMemoryUnitOfWork unitOfWork() {
    return new InMemoryUnitOfWork();
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng users.
   */
  @Bean
  Repository<User> users(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "users");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng products.
   */
  @Bean
  Repository<Product> products(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "products");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng categories.
   */
  @Bean
  Repository<Category> categories(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "categories");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng orders.
   */
  @Bean
  Repository<Order> orders(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "orders");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng vouchers.
   */
  @Bean
  Repository<Voucher> vouchers(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "vouchers");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng changes.
   */
  @Bean
  Repository<ChangeRequest> changes(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "changes");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng refunds.
   */
  @Bean
  Repository<RefundRequest> refunds(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "refunds");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng quotes.
   */
  @Bean
  Repository<PriceQuote> quotes(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "quotes");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng receipts.
   */
  @Bean
  Repository<OperationReceipt> receipts(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "receipts");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng profiles (hồ sơ ẩn danh).
   */
  @Bean
  Repository<VisitorProfile> profiles(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "profiles");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng wishlists.
   */
  @Bean
  Repository<Wishlist> wishlists(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "wishlists");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng events (sự kiện hành vi).
   */
  @Bean
  Repository<InteractionEvent> events(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "events");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng behaviors (hồ sơ hành vi).
   */
  @Bean
  Repository<BehaviorProfile> behaviors(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "behaviors");
  }

  /**
   * Đăng ký repository trong bộ nhớ cho bảng recommendations (bản ghi các lượt gợi ý).
   */
  @Bean
  Repository<RecommendationRecord> recommendations(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "recommendations");
  }
}

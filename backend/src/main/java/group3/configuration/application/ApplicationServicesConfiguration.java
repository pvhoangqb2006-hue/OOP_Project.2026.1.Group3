package group3.configuration.application;

import group3.application.account.AccountService;
import group3.application.account.UserService;
import group3.application.approval.ApprovalService;
import group3.application.cart.CartService;
import group3.application.catalog.CatalogService;
import group3.application.catalog.ProductManagementService;
import group3.application.idempotency.IdempotencyService;
import group3.application.inventory.InventoryService;
import group3.application.order.OrderService;
import group3.application.order.PaymentReconciliationService;
import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.CatalogMetadata;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.recommendation.RecommendationProvider;
import group3.application.port.security.CredentialHasher;
import group3.application.port.security.CurrentIdentity;
import group3.application.port.security.CurrentProfile;
import group3.application.port.shipping.ShippingProvider;
import group3.application.profile.ProfileService;
import group3.application.profile.ShopperContext;
import group3.application.promotion.VoucherService;
import group3.application.recommendation.RecommendationService;
import group3.application.recommendation.RecommendationSignals;
import group3.application.refund.RefundService;
import group3.application.report.ReportService;
import group3.application.security.AccessPolicy;
import group3.application.tracking.TrackingService;
import group3.application.wishlist.WishlistService;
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
import group3.infrastructure.recommendation.HttpRecommendationProvider;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * Cấu hình các bean dịch vụ ứng dụng cho profile demo; Spring truyền repository, giao dịch và adapter vào
 * constructor tương ứng.
 */
@Configuration
@Profile({"demo", "postgres"})
public class ApplicationServicesConfiguration {
  /**
   * Đăng ký đồng hồ UTC dùng chung.
   */
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  /**
   * Đăng ký bean AccessPolicy cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  AccessPolicy accessPolicy(CurrentIdentity identity, Repository<User> users) {
    return new AccessPolicy(identity, users);
  }

  /**
   * Đăng ký bean ShopperContext xác định khách hàng hoặc hồ sơ ẩn danh của yêu cầu.
   */
  @Bean
  ShopperContext shopperContext(
      CurrentIdentity identity,
      CurrentProfile profile,
      AccessPolicy access,
      Repository<VisitorProfile> profiles,
      Clock clock) {
    return new ShopperContext(identity, profile, access, profiles, clock);
  }

  /**
   * Đăng ký bean ProfileService quản lý hồ sơ ẩn danh và gộp dữ liệu khi đăng nhập.
   */
  @Bean
  ProfileService profileService(
      Repository<VisitorProfile> profiles,
      Repository<Wishlist> wishlists,
      Repository<BehaviorProfile> behaviors,
      Repository<User> users,
      UnitOfWork tx,
      AccessPolicy access,
      Clock clock) {
    return new ProfileService(profiles, wishlists, behaviors, users, tx, access, clock);
  }

  /**
   * Đăng ký bean TrackingService ghi sự kiện hành vi và cập nhật hồ sơ hành vi.
   */
  @Bean
  TrackingService trackingService(
      Repository<InteractionEvent> events,
      Repository<BehaviorProfile> behaviors,
      Repository<Product> products,
      Repository<RecommendationRecord> recommendations,
      UnitOfWork tx,
      ShopperContext shoppers,
      Clock clock,
      Environment environment) {
    return new TrackingService(events, behaviors, products, recommendations, tx, shoppers, clock,
        environment.matchesProfiles("postgres"));
  }

  /**
   * Đăng ký bean IdempotencyService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  IdempotencyService idempotency(
      Repository<OperationReceipt> receipts, UnitOfWork tx, Clock clock) {
    return new IdempotencyService(receipts, tx, clock);
  }

  /**
   * Đăng ký bean AccountService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  AccountService accountService(
      Repository<User> users, UnitOfWork tx, AccessPolicy access, CredentialHasher passwords) {
    return new AccountService(users, tx, access, passwords);
  }

  /**
   * Đăng ký bean UserService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  UserService userService(
      Repository<User> users, UnitOfWork tx, AccessPolicy access, CredentialHasher passwords) {
    return new UserService(users, tx, access, passwords);
  }

  /**
   * Đăng ký bean CatalogService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  CatalogService catalogService(
      Repository<Product> products,
      Repository<Category> categories,
      Repository<Order> orders,
      UnitOfWork tx,
      AccessPolicy access,
      java.util.Optional<CatalogMetadata> metadata) {
    return new CatalogService(products, categories, orders, tx, access,
        metadata.orElse(ids -> java.util.Map.of()));
  }

  /**
   * Đăng ký bean CartService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  CartService cartService(
      Repository<User> users,
      Repository<Product> products,
      Repository<PriceQuote> quotes,
      Repository<VisitorProfile> profiles,
      UnitOfWork tx,
      ShopperContext shoppers,
      IdempotencyService idempotency,
      TrackingService tracking,
      Clock clock) {
    return new CartService(
        users, products, quotes, profiles, tx, shoppers, idempotency, tracking, clock);
  }

  /**
   * Đăng ký bean WishlistService cho danh sách yêu thích.
   */
  @Bean
  WishlistService wishlistService(
      Repository<Wishlist> wishlists,
      Repository<Product> products,
      UnitOfWork tx,
      ShopperContext shoppers,
      TrackingService tracking,
      Clock clock) {
    return new WishlistService(wishlists, products, tx, shoppers, tracking, clock);
  }

  /**
   * Đăng ký bean VoucherService cho quản lý voucher.
   */
  @Bean
  VoucherService voucherService(
      Repository<Voucher> vouchers, UnitOfWork tx, AccessPolicy access, Clock clock) {
    return new VoucherService(vouchers, tx, access, clock);
  }

  /**
   * Đăng ký bean RecommendationService với thành phần gợi ý được chọn theo cấu hình.
   */
  @Bean
  RecommendationService recommendationService(
      Repository<Product> products,
      Repository<Order> orders,
      Repository<BehaviorProfile> behaviors,
      Repository<RecommendationRecord> records,
      Repository<InteractionEvent> events,
      Repository<VisitorProfile> profiles,
      UnitOfWork tx,
      ShopperContext shoppers,
      CurrentProfile sessions,
      RecommendationProvider provider,
      Clock clock) {
    RecommendationSignals signals = provider instanceof HttpRecommendationProvider || events instanceof group3.application.port.recommendation.RecommendationSignalReader
        ? new RecommendationSignals(events, orders, profiles, sessions) : null;
    return new RecommendationService(
        products, orders, behaviors, records, tx, shoppers, provider, clock, signals);
  }

  /**
   * Đăng ký bean ProductManagementService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  ProductManagementService productManagementService(
      Repository<Product> products,
      Repository<Category> categories,
      Repository<ChangeRequest> changes,
      UnitOfWork tx,
      AccessPolicy access) {
    return new ProductManagementService(products, categories, changes, tx, access);
  }

  /**
   * Đăng ký bean InventoryService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  InventoryService inventoryService(
      Repository<Product> products,
      Repository<ChangeRequest> changes,
      UnitOfWork tx,
      AccessPolicy access) {
    return new InventoryService(products, changes, tx, access);
  }

  /**
   * Đăng ký bean ApprovalService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  ApprovalService approvalService(
      Repository<ChangeRequest> changes,
      Repository<Product> products,
      Repository<Category> categories,
      UnitOfWork tx,
      AccessPolicy access) {
    return new ApprovalService(changes, products, categories, tx, access);
  }

  /**
   * Đăng ký bean OrderService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  OrderService orderService(
      Repository<Order> orders,
      Repository<Voucher> vouchers,
      Repository<PriceQuote> quotes,
      UnitOfWork tx,
      AccessPolicy access,
      IdempotencyService idempotency,
      PaymentGateway gateway,
      ShippingProvider shipping,
      TrackingService tracking,
      Clock clock) {
    return new OrderService(
        orders, vouchers, quotes, tx, access, idempotency, gateway, shipping, tracking, clock);
  }

  /**
   * Đăng ký bean PaymentReconciliationService; thời gian chờ đối soát lấy từ cấu hình.
   */
  @Bean
  PaymentReconciliationService paymentReconciliationService(
      Repository<Order> orders,
      Repository<RefundRequest> refunds,
      PaymentGateway gateway,
      UnitOfWork tx,
      AccessPolicy access,
      OrderService orderService,
      Clock clock,
      @Value("${fashion.reconciliation.grace-period-ms:120000}") long graceMillis) {
    return new PaymentReconciliationService(
        orders, refunds, gateway, tx, access, orderService, clock, Duration.ofMillis(graceMillis));
  }

  /**
   * Đăng ký bean RefundService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  RefundService refundService(
      Repository<RefundRequest> refunds,
      Repository<Order> orders,
      PaymentGateway gateway,
      UnitOfWork tx,
      AccessPolicy access,
      Clock clock) {
    return new RefundService(refunds, orders, gateway, tx, access, clock);
  }

  /**
   * Đăng ký bean ReportService cùng các thành phần phụ thuộc cho profile demo.
   */
  @Bean
  ReportService reportService(
      Repository<Order> orders, Repository<Product> products, UnitOfWork tx, AccessPolicy access) {
    return new ReportService(orders, products, tx, access);
  }
}

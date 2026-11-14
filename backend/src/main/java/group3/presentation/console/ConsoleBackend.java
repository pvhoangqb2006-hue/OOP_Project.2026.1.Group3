package group3.presentation.console;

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
import group3.application.port.persistence.Repository;
import group3.application.profile.ShopperContext;
import group3.application.promotion.VoucherService;
import group3.application.recommendation.RecommendationService;
import group3.application.recommendation.RuleBasedRecommendationProvider;
import group3.application.refund.RefundService;
import group3.application.report.ReportService;
import group3.application.security.AccessPolicy;
import group3.application.tracking.TrackingService;
import group3.application.wishlist.WishlistService;
import group3.domain.account.Manager;
import group3.domain.account.Role;
import group3.domain.account.Staff;
import group3.domain.account.User;
import group3.domain.approval.ChangeRequest;
import group3.domain.cart.PriceQuote;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.idempotency.OperationReceipt;
import group3.domain.order.Order;
import group3.domain.profile.VisitorProfile;
import group3.domain.promotion.FixedVoucher;
import group3.domain.promotion.PercentVoucher;
import group3.domain.promotion.Voucher;
import group3.domain.recommendation.RecommendationRecord;
import group3.domain.refund.RefundRequest;
import group3.domain.tracking.BehaviorProfile;
import group3.domain.tracking.InteractionEvent;
import group3.domain.wishlist.Wishlist;
import group3.infrastructure.payment.SimulatedPaymentGateway;
import group3.infrastructure.persistence.memory.InMemoryRepository;
import group3.infrastructure.persistence.memory.InMemoryUnitOfWork;
import group3.infrastructure.security.SpringCredentialHasher;
import group3.infrastructure.shipping.SimulatedShippingProvider;
import group3.shared.exception.AccessDeniedException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;

/**
 * Lắp ráp backend độc lập cho chương trình console. Dùng đúng service nghiệp vụ, kho RAM và adapter demo
 * của ứng dụng web; dữ liệu không được chia sẻ với server HTTP đang chạy.
 */
public final class ConsoleBackend {
  private final InMemoryUnitOfWork tx = new InMemoryUnitOfWork();
  private final Repository<User> users = new InMemoryRepository<>(tx, "users");
  private final SpringCredentialHasher passwords =
      new SpringCredentialHasher(PasswordEncoderFactories.createDelegatingPasswordEncoder());
  private String currentUserId;

  public final AccountService accounts;
  public final UserService userManagement;
  public final CatalogService catalog;
  public final ProductManagementService products;
  public final ApprovalService approvals;
  public final InventoryService inventory;
  public final CartService carts;
  public final OrderService orders;
  public final RefundService refunds;
  public final ReportService reports;
  public final VoucherService vouchers;
  public final WishlistService wishlists;
  public final RecommendationService recommendations;
  public final PaymentReconciliationService reconciliation;
  public final SimulatedPaymentGateway gateway = new SimulatedPaymentGateway();
  public final Clock clock;

  /** Khởi tạo toàn bộ service và dữ liệu mẫu chỉ dành cho lần chạy console này. */
  public ConsoleBackend(Clock clock) {
    this.clock = Guard.notNull(clock, "Clock");
    Repository<Product> productRows = new InMemoryRepository<>(tx, "products");
    Repository<Category> categories = new InMemoryRepository<>(tx, "categories");
    Repository<Order> orderRows = new InMemoryRepository<>(tx, "orders");
    Repository<Voucher> vouchers = new InMemoryRepository<>(tx, "vouchers");
    Repository<ChangeRequest> changes = new InMemoryRepository<>(tx, "changes");
    Repository<PriceQuote> quotes = new InMemoryRepository<>(tx, "quotes");
    Repository<OperationReceipt> receipts = new InMemoryRepository<>(tx, "receipts");
    Repository<RefundRequest> refundRows = new InMemoryRepository<>(tx, "refunds");
    Repository<VisitorProfile> profiles = new InMemoryRepository<>(tx, "profiles");
    Repository<Wishlist> wishlistRows = new InMemoryRepository<>(tx, "wishlists");
    Repository<InteractionEvent> events = new InMemoryRepository<>(tx, "events");
    Repository<BehaviorProfile> behaviors = new InMemoryRepository<>(tx, "behaviors");
    Repository<RecommendationRecord> records = new InMemoryRepository<>(tx, "recommendations");
    AccessPolicy access = new AccessPolicy(() -> currentUserId, users);
    // Console không có phiên trình duyệt nên không có hồ sơ ẩn danh.
    ShopperContext shoppers = new ShopperContext(() -> currentUserId, () -> null, access, profiles, clock);
    TrackingService tracking =
        new TrackingService(events, behaviors, productRows, records, tx, shoppers, clock);
    IdempotencyService idempotency = new IdempotencyService(receipts, tx, clock);
    accounts = new AccountService(users, tx, access, passwords);
    userManagement = new UserService(users, tx, access, passwords);
    catalog = new CatalogService(productRows, categories, orderRows, tx, access);
    products = new ProductManagementService(productRows, categories, changes, tx, access);
    approvals = new ApprovalService(changes, productRows, categories, tx, access);
    inventory = new InventoryService(productRows, changes, tx, access);
    carts = new CartService(users, productRows, quotes, profiles, tx, shoppers, idempotency, tracking, clock);
    orders = new OrderService(orderRows, vouchers, quotes, tx, access, idempotency,
        gateway, new SimulatedShippingProvider(), tracking, clock);
    refunds = new RefundService(refundRows, orderRows, gateway, tx, access, clock);
    reports = new ReportService(orderRows, productRows, tx, access);
    this.vouchers = new VoucherService(vouchers, tx, access, clock);
    wishlists = new WishlistService(wishlistRows, productRows, tx, shoppers, tracking, clock);
    recommendations = new RecommendationService(productRows, orderRows, behaviors, records, tx, shoppers,
        new RuleBasedRecommendationProvider(), clock);
    reconciliation = new PaymentReconciliationService(orderRows, refundRows, gateway, tx, access, orders,
        clock, PaymentReconciliationService.DEFAULT_GRACE_PERIOD);
    seed(vouchers);
  }

  /** Chọn vai trò không cấp quyền: email/mật khẩu và vai trò thực tế đều phải khớp. */
  public User login(Role expectedRole, String email, String password) {
    logout();
    String normalized = Guard.email(email);
    User user = tx.read(() -> users.findAll().stream()
        .filter(u -> u.getEmail().equals(normalized))
        .findFirst().orElseThrow(() -> new AccessDeniedException("INVALID_CREDENTIALS")));
    if (!passwords.matches(password, user.getPasswordHash()))
      throw new AccessDeniedException("INVALID_CREDENTIALS");
    user.ensureActive();
    if (user.getRole() != expectedRole) throw new AccessDeniedException("ROLE_MISMATCH");
    currentUserId = user.getId();
    return accounts.viewProfile();
  }

  /** Xóa danh tính để mọi service cần đăng nhập từ chối truy cập. */
  public void logout() {
    currentUserId = null;
  }

  private void seed(Repository<Voucher> vouchers) {
    // Tài khoản mẫu chỉ thuộc console, không tạo tài khoản cho HTTP server.
    String encoded = passwords.encode("Demo123!");
    Manager manager = new Manager("manager@demo.local", encoded, "Quản lý mẫu", "0901000001", "Quản lý");
    Staff staff = new Staff("staff@demo.local", encoded, "Nhân viên mẫu", "0901000002", "Bán hàng");
    tx.run(() -> {
      users.insert(manager);
      users.insert(staff);
      LocalDate expiry = LocalDate.now(clock).plusYears(1);
      vouchers.insert(new FixedVoucher("GIAM20K", Money.of(100000), expiry, 100, Money.of(20000)));
      vouchers.insert(new PercentVoucher("GIAM10", Money.of(100000), expiry, 100, 10, Money.of(50000)));
    });
    accounts.register("customer@demo.local", "Demo123!", "Khách hàng mẫu", "0901000003");
    currentUserId = manager.getId();
    try {
      Category shirts = products.addCategory("Áo");
      Category trousers = products.addCategory("Quần");
      var shirt = products.addProduct("Áo cotton", "Áo mẫu để kiểm tra backend", "Group3",
          shirts.getId(), Money.of(150000), List.of("M", "L"), List.of("Đen", "Trắng"), 20);
      approvals.approve(shirt.getId());
      var trouser = products.addProduct("Quần kaki", "Quần mẫu để kiểm tra backend", "Group3",
          trousers.getId(), Money.of(250000), List.of("M", "L"), List.of("Đen"), 10);
      approvals.approve(trouser.getId());
    } finally {
      logout();
    }
  }
}

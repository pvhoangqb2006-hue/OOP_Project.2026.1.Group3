package group3.support.fixture;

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
import group3.application.port.persistence.Repository;
import group3.application.port.recommendation.RecommendationProvider;
import group3.application.port.security.CredentialHasher;
import group3.application.port.shipping.ShippingProvider;
import group3.application.profile.ProfileService;
import group3.application.profile.ShopperContext;
import group3.application.promotion.VoucherService;
import group3.application.recommendation.RecommendationService;
import group3.application.recommendation.RuleBasedRecommendationProvider;
import group3.application.refund.RefundService;
import group3.application.report.ReportService;
import group3.application.security.AccessPolicy;
import group3.application.tracking.TrackingService;
import group3.application.wishlist.WishlistService;
import group3.domain.account.Address;
import group3.domain.account.Manager;
import group3.domain.account.Staff;
import group3.domain.account.User;
import group3.domain.approval.ChangeRequest;
import group3.domain.cart.Cart;
import group3.domain.cart.PriceQuote;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductChangeRequest;
import group3.domain.idempotency.OperationReceipt;
import group3.domain.order.Order;
import group3.domain.order.PaymentMethod;
import group3.domain.profile.VisitorProfile;
import group3.domain.promotion.Voucher;
import group3.domain.recommendation.RecommendationRecord;
import group3.domain.refund.RefundRequest;
import group3.domain.tracking.BehaviorProfile;
import group3.domain.tracking.InteractionEvent;
import group3.domain.wishlist.Wishlist;
import group3.infrastructure.payment.SimulatedPaymentGateway;
import group3.infrastructure.persistence.memory.InMemoryRepository;
import group3.infrastructure.persistence.memory.InMemoryUnitOfWork;
import group3.infrastructure.shipping.SimulatedShippingProvider;
import group3.shared.money.Money;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Dữ liệu và service dùng chung cho test; mỗi instance có kho RAM, danh tính và đồng hồ riêng. */
public final class BackendFixture {
  public final InMemoryUnitOfWork tx = new InMemoryUnitOfWork();
  public final Repository<User> users = new InMemoryRepository<>(tx, "users");
  public final Repository<Product> products = new InMemoryRepository<>(tx, "products");
  public final Repository<Category> categories = new InMemoryRepository<>(tx, "categories");
  public final Repository<Order> orderRows = new InMemoryRepository<>(tx, "orders");
  public final Repository<Voucher> vouchers = new InMemoryRepository<>(tx, "vouchers");
  public final Repository<ChangeRequest> changes = new InMemoryRepository<>(tx, "changes");
  public final Repository<PriceQuote> quotes = new InMemoryRepository<>(tx, "quotes");
  public final Repository<OperationReceipt> receipts = new InMemoryRepository<>(tx, "receipts");
  public final Repository<RefundRequest> refundRows = new InMemoryRepository<>(tx, "refunds");
  public final Repository<VisitorProfile> profiles = new InMemoryRepository<>(tx, "profiles");
  public final Repository<Wishlist> wishlistRows = new InMemoryRepository<>(tx, "wishlists");
  public final Repository<InteractionEvent> events = new InMemoryRepository<>(tx, "events");
  public final Repository<BehaviorProfile> behaviors = new InMemoryRepository<>(tx, "behaviors");
  public final Repository<RecommendationRecord> recommendationRows =
      new InMemoryRepository<>(tx, "recommendations");
  public final ThreadLocal<String> identity = new ThreadLocal<>();
  public final ThreadLocal<String> profile = new ThreadLocal<>();
  public final AccessPolicy access = new AccessPolicy(identity::get, users);
  public final CredentialHasher passwords =
      new CredentialHasher() {
        public String encode(String value) {
          return "test-only:" + value;
        }

        public boolean matches(String value, String encoded) {
          return encoded.equals(encode(value));
        }
      };
  public final MutableClock clock = new MutableClock(Instant.parse("2026-10-21T00:00:00Z"));
  public final ShopperContext shoppers =
      new ShopperContext(identity::get, profile::get, access, profiles, clock);
  public final TrackingService tracking =
      new TrackingService(events, behaviors, products, recommendationRows, tx, shoppers, clock);
  public final IdempotencyService idempotency = new IdempotencyService(receipts, tx, clock);
  public final SimulatedPaymentGateway gateway = new SimulatedPaymentGateway();
  public final ShippingProvider shipping = new SimulatedShippingProvider();
  public final AccountService accounts = new AccountService(users, tx, access, passwords);
  public final UserService userService = new UserService(users, tx, access, passwords);
  public final ProductManagementService management =
      new ProductManagementService(products, categories, changes, tx, access);
  public final ApprovalService approvals = new ApprovalService(changes, products, categories, tx, access);
  public final InventoryService inventory = new InventoryService(products, changes, tx, access);
  public final CartService carts =
      new CartService(
          users, products, quotes, profiles, tx, shoppers, idempotency, tracking, clock);
  public final CatalogService catalog = new CatalogService(products, categories, orderRows, tx, access);
  public final ReportService reports = new ReportService(orderRows, products, tx, access);
  public final OrderService orders = orderService(orderRows, gateway);
  public final RefundService refunds =
      new RefundService(refundRows, orderRows, gateway, tx, access, clock);
  public final ProfileService profileService =
      new ProfileService(profiles, wishlistRows, behaviors, users, tx, access, clock);
  public final WishlistService wishlists =
      new WishlistService(wishlistRows, products, tx, shoppers, tracking, clock);
  public final VoucherService voucherService = new VoucherService(vouchers, tx, access, clock);
  public final PaymentReconciliationService reconciliation =
      reconciliation(gateway, Duration.ofMinutes(2));
  public final Address address = new Address("Buyer", "0901000003", "Street", "City");
  public final String manager, staff, customer, category, product, sku;

  public BackendFixture() {
    Manager managerUser =
        new Manager(
            "manager@example.test",
            passwords.encode("password"),
            "Manager",
            "0901000001",
            "Manager");
    Staff staffUser =
        new Staff(
            "staff@example.test", passwords.encode("password"), "Staff", "0901000002", "Staff");
    tx.run(
        () -> {
          users.insert(managerUser);
          users.insert(staffUser);
        });
    manager = managerUser.getId();
    staff = staffUser.getId();
    customer = accounts.register("buyer@example.test", "password", "Buyer", "0901000003").getId();
    identity.set(manager);
    category = management.addCategory("Category").getId();
    ProductChangeRequest request =
        management.addProduct(
            "Product A",
            "Demo",
            "Brand A",
            category,
            Money.of(100000),
            List.of("M"),
            List.of("Black"),
            10);
    product = request.getProduct().getId();
    sku = request.getProduct().getVariants().getFirst().getId();
    approvals.approve(request.getId());
    identity.set(customer);
  }

  public OrderService orderService(Repository<Order> rows, PaymentGateway payment) {
    return new OrderService(
        rows, vouchers, quotes, tx, access, idempotency, payment, shipping, tracking, clock);
  }

  public PaymentReconciliationService reconciliation(PaymentGateway payment, Duration grace) {
    return new PaymentReconciliationService(
        orderRows, refundRows, payment, tx, access, orders, clock, grace);
  }

  public RecommendationService recommendations(RecommendationProvider provider) {
    return new RecommendationService(
        products, orderRows, behaviors, recommendationRows, tx, shoppers, provider, clock);
  }

  public RecommendationService recommendations() {
    return recommendations(new RuleBasedRecommendationProvider());
  }

  /** Đồng hồ cố định có thể tua để kiểm tra hạn và thời gian chờ đối soát. */
  public static final class MutableClock extends Clock {
    private volatile Instant now;

    public MutableClock(Instant start) {
      now = start;
    }

    public void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  public Cart cart(int quantity) {
    Cart current = carts.viewCart();
    return carts.setQuantity(sku, quantity, current.getRevision(), UUID.randomUUID().toString());
  }

  public Order place(PaymentMethod method) {
    return place(orders, method, UUID.randomUUID().toString(), null);
  }

  public Order place(OrderService service, PaymentMethod method, String key, String voucher) {
    var quoted = carts.quotedCart();
    return service.placeOrder(
        quoted.quote().getId(), quoted.cart().getRevision(), address, method, voucher, key);
  }

  public Product currentProduct() {
    return tx.read(() -> products.getById(product));
  }

  public int stock() {
    return currentProduct().getVariants().getFirst().getStock();
  }

  public String addProduct(String name, String brand) {
    identity.set(manager);
    var request =
        management.addProduct(
            name, "Demo", brand, category, Money.of(100000), List.of("M"), List.of("White"), 10);
    approvals.approve(request.getId());
    identity.set(customer);
    return request.getProduct().getId();
  }
}

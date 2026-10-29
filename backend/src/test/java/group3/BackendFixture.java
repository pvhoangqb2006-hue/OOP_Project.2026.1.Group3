package group3;

import group3.application.account.AccountService;
import group3.application.account.UserService;
import group3.application.approval.ApprovalService;
import group3.application.cart.CartService;
import group3.application.catalog.CatalogService;
import group3.application.catalog.ProductManagementService;
import group3.application.idempotency.IdempotencyService;
import group3.application.inventory.InventoryService;
import group3.application.order.OrderService;
import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.Repository;
import group3.application.port.security.CredentialHasher;
import group3.application.port.shipping.ShippingProvider;
import group3.application.report.ReportService;
import group3.application.security.AccessPolicy;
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
import group3.domain.promotion.Voucher;
import group3.infrastructure.payment.SimulatedPaymentGateway;
import group3.infrastructure.persistence.memory.InMemoryRepository;
import group3.infrastructure.persistence.memory.InMemoryUnitOfWork;
import group3.infrastructure.shipping.SimulatedShippingProvider;
import group3.shared.money.Money;
import java.time.*;
import java.util.*;

final class BackendFixture {
  final InMemoryUnitOfWork tx = new InMemoryUnitOfWork();
  final Repository<User> users = new InMemoryRepository<>(tx, "users");
  final Repository<Product> products = new InMemoryRepository<>(tx, "products");
  final Repository<Category> categories = new InMemoryRepository<>(tx, "categories");
  final Repository<Order> orderRows = new InMemoryRepository<>(tx, "orders");
  final Repository<Voucher> vouchers = new InMemoryRepository<>(tx, "vouchers");
  final Repository<ChangeRequest> changes = new InMemoryRepository<>(tx, "changes");
  final Repository<PriceQuote> quotes = new InMemoryRepository<>(tx, "quotes");
  final Repository<OperationReceipt> receipts = new InMemoryRepository<>(tx, "receipts");
  final ThreadLocal<String> identity = new ThreadLocal<>();
  final AccessPolicy access = new AccessPolicy(identity::get, users);
  final CredentialHasher passwords =
      new CredentialHasher() {
        public String encode(String value) {
          return "test-only:" + value;
        }

        public boolean matches(String value, String encoded) {
          return encoded.equals(encode(value));
        }
      };
  final Clock clock = Clock.fixed(Instant.parse("2026-10-21T00:00:00Z"), ZoneOffset.UTC);
  final IdempotencyService idempotency = new IdempotencyService(receipts, tx, clock);
  final SimulatedPaymentGateway gateway = new SimulatedPaymentGateway();
  final ShippingProvider shipping = new SimulatedShippingProvider();
  final AccountService accounts = new AccountService(users, tx, access, passwords);
  final UserService userService = new UserService(users, tx, access, passwords);
  final ProductManagementService management =
      new ProductManagementService(products, categories, changes, tx, access);
  final ApprovalService approvals = new ApprovalService(changes, products, tx, access);
  final InventoryService inventory = new InventoryService(products, changes, tx, access);
  final CartService carts =
      new CartService(users, products, quotes, tx, access, idempotency, clock);
  final CatalogService catalog = new CatalogService(products, categories, orderRows, tx, access);
  final ReportService reports = new ReportService(orderRows, products, tx, access);
  final OrderService orders = orderService(orderRows, gateway);
  final Address address = new Address("Buyer", "0901000003", "Street", "City");
  final String manager, staff, customer, category, product, sku;

  BackendFixture() {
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

  OrderService orderService(Repository<Order> rows, PaymentGateway payment) {
    return new OrderService(
        rows, vouchers, quotes, tx, access, idempotency, payment, shipping, clock);
  }

  Cart cart(int quantity) {
    Cart current = carts.viewCart();
    return carts.setQuantity(sku, quantity, current.getRevision(), UUID.randomUUID().toString());
  }

  Order place(PaymentMethod method) {
    return place(orders, method, UUID.randomUUID().toString(), null);
  }

  Order place(OrderService service, PaymentMethod method, String key, String voucher) {
    var quoted = carts.quotedCart();
    return service.placeOrder(
        quoted.quote().getId(), quoted.cart().getRevision(), address, method, voucher, key);
  }

  Product currentProduct() {
    return tx.read(() -> products.getById(product));
  }

  int stock() {
    return currentProduct().getVariants().getFirst().getStock();
  }

  String addProduct(String name, String brand) {
    identity.set(manager);
    var request =
        management.addProduct(
            name, "Demo", brand, category, Money.of(100000), List.of("M"), List.of("White"), 10);
    approvals.approve(request.getId());
    identity.set(customer);
    return request.getProduct().getId();
  }
}

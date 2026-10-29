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
import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.security.CredentialHasher;
import group3.application.port.security.CurrentIdentity;
import group3.application.port.shipping.ShippingProvider;
import group3.application.refund.RefundService;
import group3.application.report.ReportService;
import group3.application.security.AccessPolicy;
import group3.domain.account.User;
import group3.domain.approval.ChangeRequest;
import group3.domain.cart.PriceQuote;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.idempotency.OperationReceipt;
import group3.domain.order.Order;
import group3.domain.promotion.Voucher;
import group3.domain.refund.RefundRequest;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Demo-profile application use-case wiring. */
@Configuration
@Profile("demo")
public class ApplicationServicesConfiguration {
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  AccessPolicy accessPolicy(CurrentIdentity identity, Repository<User> users) {
    return new AccessPolicy(identity, users);
  }

  @Bean
  IdempotencyService idempotency(
      Repository<OperationReceipt> receipts, UnitOfWork tx, Clock clock) {
    return new IdempotencyService(receipts, tx, clock);
  }

  @Bean
  AccountService accountService(
      Repository<User> users, UnitOfWork tx, AccessPolicy access, CredentialHasher passwords) {
    return new AccountService(users, tx, access, passwords);
  }

  @Bean
  UserService userService(
      Repository<User> users, UnitOfWork tx, AccessPolicy access, CredentialHasher passwords) {
    return new UserService(users, tx, access, passwords);
  }

  @Bean
  CatalogService catalogService(
      Repository<Product> products,
      Repository<Category> categories,
      Repository<Order> orders,
      UnitOfWork tx,
      AccessPolicy access) {
    return new CatalogService(products, categories, orders, tx, access);
  }

  @Bean
  CartService cartService(
      Repository<User> users,
      Repository<Product> products,
      Repository<PriceQuote> quotes,
      UnitOfWork tx,
      AccessPolicy access,
      IdempotencyService idempotency,
      Clock clock) {
    return new CartService(users, products, quotes, tx, access, idempotency, clock);
  }

  @Bean
  ProductManagementService productManagementService(
      Repository<Product> products,
      Repository<Category> categories,
      Repository<ChangeRequest> changes,
      UnitOfWork tx,
      AccessPolicy access) {
    return new ProductManagementService(products, categories, changes, tx, access);
  }

  @Bean
  InventoryService inventoryService(
      Repository<Product> products,
      Repository<ChangeRequest> changes,
      UnitOfWork tx,
      AccessPolicy access) {
    return new InventoryService(products, changes, tx, access);
  }

  @Bean
  ApprovalService approvalService(
      Repository<ChangeRequest> changes,
      Repository<Product> products,
      UnitOfWork tx,
      AccessPolicy access) {
    return new ApprovalService(changes, products, tx, access);
  }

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
      Clock clock) {
    return new OrderService(
        orders, vouchers, quotes, tx, access, idempotency, gateway, shipping, clock);
  }

  @Bean
  RefundService refundService(
      Repository<RefundRequest> refunds,
      Repository<Order> orders,
      PaymentGateway gateway,
      UnitOfWork tx,
      AccessPolicy access) {
    return new RefundService(refunds, orders, gateway, tx, access);
  }

  @Bean
  ReportService reportService(
      Repository<Order> orders, Repository<Product> products, UnitOfWork tx, AccessPolicy access) {
    return new ReportService(orders, products, tx, access);
  }
}

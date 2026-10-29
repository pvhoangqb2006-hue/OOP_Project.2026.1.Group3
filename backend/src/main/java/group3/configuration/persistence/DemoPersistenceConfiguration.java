package group3.configuration.persistence;

import group3.application.port.persistence.Repository;
import group3.domain.account.User;
import group3.domain.approval.ChangeRequest;
import group3.domain.cart.PriceQuote;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.idempotency.OperationReceipt;
import group3.domain.order.Order;
import group3.domain.promotion.Voucher;
import group3.domain.refund.RefundRequest;
import group3.infrastructure.persistence.memory.InMemoryRepository;
import group3.infrastructure.persistence.memory.InMemoryUnitOfWork;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Demo-profile repositories and transaction storage. */
@Configuration
@Profile("demo")
public class DemoPersistenceConfiguration {
  @Bean
  InMemoryUnitOfWork unitOfWork() {
    return new InMemoryUnitOfWork();
  }

  @Bean
  Repository<User> users(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "users");
  }

  @Bean
  Repository<Product> products(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "products");
  }

  @Bean
  Repository<Category> categories(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "categories");
  }

  @Bean
  Repository<Order> orders(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "orders");
  }

  @Bean
  Repository<Voucher> vouchers(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "vouchers");
  }

  @Bean
  Repository<ChangeRequest> changes(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "changes");
  }

  @Bean
  Repository<RefundRequest> refunds(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "refunds");
  }

  @Bean
  Repository<PriceQuote> quotes(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "quotes");
  }

  @Bean
  Repository<OperationReceipt> receipts(InMemoryUnitOfWork tx) {
    return new InMemoryRepository<>(tx, "receipts");
  }
}

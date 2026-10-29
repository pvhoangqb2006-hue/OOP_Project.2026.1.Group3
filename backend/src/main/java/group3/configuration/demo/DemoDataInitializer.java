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
import org.springframework.stereotype.Component;

/** Explicit opt-in fixtures. Credentials come from the environment; no automatic manager login. */
@Component

@Profile("demo")

@ConditionalOnProperty(name = "fashion.demo.seed", havingValue = "true")

public final class DemoDataInitializer implements ApplicationRunner {
  private final UnitOfWork tx;
  private final Repository<User> users;
  private final Repository<Product> products;
  private final Repository<Category> categories;
  private final CredentialHasher hasher;
  private final Environment environment;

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

  public void run(ApplicationArguments arguments) {
    String email = environment.getRequiredProperty("fashion.demo.admin-email");

    String password = environment.getRequiredProperty("fashion.demo.admin-password");

    String encoded = hasher.encode(Guard.password(password));

    tx.run(
        () -> {
          if (users.findAll().stream().anyMatch(u -> u.getEmail().equals(Guard.email(email))))
            throw new ConflictException("DEMO_ALREADY_INITIALIZED");

          Manager manager = new Manager(email, encoded, "Demo manager", "0901000001", "Manager");

          users.insert(manager);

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

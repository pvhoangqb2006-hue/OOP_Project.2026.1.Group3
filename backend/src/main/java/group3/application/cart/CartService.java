package group3.application.cart;

import group3.application.idempotency.IdempotencyService;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Customer;
import group3.domain.account.User;
import group3.domain.cart.Cart;
import group3.domain.cart.PriceQuote;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductVariant;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import java.time.*;

public final class CartService {
  private final Repository<User> users;
  private final Repository<Product> products;
  private final Repository<PriceQuote> quotes;
  private final UnitOfWork tx;
  private final AccessPolicy access;
  private final IdempotencyService idempotency;
  private final Clock clock;

  public CartService(
      Repository<User> users,
      Repository<Product> products,
      Repository<PriceQuote> quotes,
      UnitOfWork tx,
      AccessPolicy access,
      IdempotencyService idempotency,
      Clock clock) {
    this.users = users;
    this.products = products;
    this.quotes = quotes;
    this.tx = tx;
    this.access = access;
    this.idempotency = idempotency;
    this.clock = clock;
  }

  public Cart viewCart() {
    return tx.read(() -> access.customer().getCart());
  }

  public record QuotedCart(Cart cart, PriceQuote quote) {}

  public QuotedCart quotedCart() {
    return tx.write(
        () -> {
          Customer user = access.customer();
          PriceQuote quote = new PriceQuote(user, clock.instant().plus(Duration.ofMinutes(10)));
          quotes.insert(quote);
          return new QuotedCart(user.getCart(), quote);
        });
  }

  public PriceQuote quote() {
    return tx.write(
        () -> {
          Customer user = access.customer();
          PriceQuote quote = new PriceQuote(user, clock.instant().plus(Duration.ofMinutes(10)));
          quotes.insert(quote);
          return quote;
        });
  }

  public Cart setQuantity(String sku, int quantity, long revision, String key) {
    return tx.write(
        () -> {
          Customer user = access.customer();
          return idempotency.execute(
              user.getId(),
              "cart.put",
              key,
              Fingerprint.of(sku, "" + quantity, "" + revision),
              () -> {
                checkRevision(user.getCart(), revision);
                ProductVariant variant = variant(sku);
                boolean exists =
                    user.getCart().getItems().stream()
                        .anyMatch(i -> i.getVariant().equals(variant));
                if (exists) user.getCart().updateQuantity(variant, quantity);
                else user.getCart().add(variant, quantity);
                users.save(user);
                return user.getCart();
              });
        });
  }

  public Cart removeFromCart(String sku, long revision, String key) {
    return tx.write(
        () -> {
          Customer user = access.customer();
          return idempotency.execute(
              user.getId(),
              "cart.delete",
              key,
              Fingerprint.of(sku, "" + revision),
              () -> {
                checkRevision(user.getCart(), revision);
                user.getCart().getItems().stream()
                    .filter(i -> i.getVariant().getId().equals(sku))
                    .findFirst()
                    .ifPresent(i -> user.getCart().remove(i.getVariant()));
                users.save(user);
                return user.getCart();
              });
        });
  }

  private void checkRevision(Cart cart, long expected) {
    if (cart.getRevision() != expected) throw new ConflictException("CART_REVISION_MISMATCH");
  }

  private ProductVariant variant(String id) {
    return products.findAll().stream()
        .flatMap(p -> p.getVariants().stream())
        .filter(v -> v.getId().equals(id))
        .findFirst()
        .orElseThrow(() -> new NotFoundException("RESOURCE_NOT_FOUND"));
  }
}

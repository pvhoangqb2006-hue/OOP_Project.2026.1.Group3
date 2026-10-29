package group3.domain.cart;

import group3.domain.account.Customer;
import group3.domain.common.BaseEntity;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import java.time.Instant;
import java.util.*;

public final class PriceQuote extends BaseEntity {
  private final String owner;
  private final long cartRevision;
  private final Instant expiresAt;
  private final Map<String, Money> prices;

  public PriceQuote(Customer customer, Instant expiresAt) {
    this.owner = customer.getId();
    this.cartRevision = customer.getCart().getRevision();
    this.expiresAt = expiresAt;
    Map<String, Money> values = new HashMap<>();
    for (CartItem item : customer.getCart().getItems())
      values.put(item.getVariant().getId(), item.getVariant().getProduct().getPrice());
    this.prices = Map.copyOf(values);
  }

  public void verify(Customer customer, long expectedRevision, Instant now) {
    if (!owner.equals(customer.getId())) throw new ConflictException("QUOTE_OWNER_MISMATCH");
    if (!now.isBefore(expiresAt)) throw new ConflictException("QUOTE_EXPIRED");
    if (cartRevision != expectedRevision || customer.getCart().getRevision() != expectedRevision)
      throw new ConflictException("CART_REVISION_MISMATCH");
    for (CartItem item : customer.getCart().getItems()) {
      if (!item.getVariant().getProduct().getPrice().equals(prices.get(item.getVariant().getId())))
        throw new ConflictException("PRICE_CHANGED");
    }
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }
}

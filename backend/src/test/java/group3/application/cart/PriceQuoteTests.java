package group3.application.cart;

import group3.support.fixture.BackendFixture;
import group3.domain.account.Customer;
import group3.domain.order.PaymentMethod;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử riêng tính năng PriceQuote; mỗi test có bộ dữ liệu độc lập. */
class PriceQuoteTests {
  @Test
  void expiredOrForeignQuoteCannotAuthorizeCheckout() {
    var f = new BackendFixture();
    f.cart(1);
    var quote = f.carts.quotedCart();
    Customer customer = (Customer) f.tx.read(() -> f.users.getById(f.customer));
    ConflictException expired =
        assertThrows(
            ConflictException.class,
            () ->
                quote
                    .quote()
                    .verify(
                        customer,
                        quote.cart().getRevision(),
                        f.clock.instant().plus(Duration.ofMinutes(10))));
    assertEquals("QUOTE_EXPIRED", expired.getMessage());
    Customer other = f.accounts.register("other@example.test", "password", "Other", "0901000004");
    ConflictException foreign =
        assertThrows(
            ConflictException.class,
            () -> quote.quote().verify(other, quote.cart().getRevision(), f.clock.instant()));
    assertEquals("QUOTE_OWNER_MISMATCH", foreign.getMessage());
  }

  @Test
  void changedPriceRequiresNewQuoteAndDoesNotChargeOrConsumeCart() {
    var f = new BackendFixture();
    f.cart(1);
    var quote = f.carts.quotedCart();
    f.identity.set(f.manager);
    var change = f.management.managePrice(f.product, Money.of(200000));
    f.approvals.approve(change.getId());
    f.identity.set(f.customer);
    ConflictException error =
        assertThrows(
            ConflictException.class,
            () ->
                f.orders.placeOrder(
                    quote.quote().getId(),
                    quote.cart().getRevision(),
                    f.address,
                    PaymentMethod.CARD,
                    null,
                    "price-change"));
    assertEquals("PRICE_CHANGED", error.getMessage());
    assertEquals(0, f.gateway.chargeCount());
    assertEquals(1, f.carts.viewCart().getTotalQuantity());
    assertEquals(10, f.stock());
  }
}

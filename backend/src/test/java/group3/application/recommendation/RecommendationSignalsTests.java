package group3.application.recommendation;

import static org.junit.jupiter.api.Assertions.*;

import group3.application.port.recommendation.RecommendationResult;
import group3.application.port.security.CurrentProfile;
import group3.application.tracking.TrackingService.EventCommand;
import group3.domain.catalog.Product;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.recommendation.RecommendationPlacement;
import group3.shared.money.Money;
import group3.support.fixture.BackendFixture;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecommendationSignalsTests {
  @Test
  void confirmedOrdersCountForPersonalHistoryWhileOnlySettledOrdersCountForSales() {
    var f = new BackendFixture();
    Instant firstSession = f.clock.instant();
    deliver(f);
    deliver(f);
    f.clock.advance(Duration.ofDays(2));
    deliver(f);
    f.clock.advance(Duration.ofDays(1));
    f.cart(1);
    f.place(PaymentMethod.COD);

    var original = new RecommendationSignals(f.events, f.orderRows, f.profiles, session(firstSession));
    var result = f.tx.read(() -> original.collect(f.shoppers.optional(), Set.of(f.product), f.clock.instant()));
    assertFalse(result.returningCustomer());
    assertEquals(List.of(LocalDate.parse("2026-10-24"), LocalDate.parse("2026-10-23"), LocalDate.parse("2026-10-21")),
        result.purchases().stream().map(basket -> basket.day()).toList());
    assertTrue(result.purchases().stream().allMatch(basket -> basket.productIds().equals(List.of(f.product))));
    assertEquals(Map.of(f.product, 2), result.recentSales());
    assertEquals(3, result.purchaseDays365());
    assertEquals(3, result.purchaseHistory().getFirst().purchaseDays());

    var returning = new RecommendationSignals(f.events, f.orderRows, f.profiles, session(f.clock.instant()));
    assertTrue(f.tx.read(() -> returning.collect(f.shoppers.optional(), Set.of(), f.clock.instant()))
        .returningCustomer());
    f.identity.remove();
    var stranger = f.tx.read(() -> returning.collect(f.shoppers.optional(), Set.of(), f.clock.instant()));
    assertFalse(stranger.returningCustomer());
    assertTrue(stranger.purchases().isEmpty());
    assertTrue(stranger.interactions().isEmpty());
  }

  @Test
  void successfulCheckoutSuppliesPersonalPurchaseImmediatelyAndCancellationRemovesIt() {
    var f = new BackendFixture();
    var signals = new RecommendationSignals(f.events, f.orderRows, f.profiles, () -> null);
    var eligible = Set.of(f.product);
    f.cart(1);
    var cod = f.place(PaymentMethod.COD);
    assertEquals(OrderStatus.CONFIRMED, cod.getStatus());
    assertFalse(cod.getPayment().isPaid());
    var placed = f.tx.read(() -> signals.collect(f.shoppers.optional(), eligible, f.clock.instant()));
    assertEquals(List.of(f.product), placed.purchases().getFirst().productIds());
    assertEquals(1, placed.purchaseDays365());
    assertTrue(placed.recentSales().isEmpty());
    f.orders.cancelOrder(cod.getId());
    var cancelled = f.tx.read(() -> signals.collect(f.shoppers.optional(), eligible, f.clock.instant()));
    assertTrue(cancelled.purchaseHistory().isEmpty());
    f.cart(1);
    var card = f.place(PaymentMethod.CARD);
    assertTrue(card.getPayment().isPaid());
    var paid = f.tx.read(() -> signals.collect(f.shoppers.optional(), eligible, f.clock.instant()));
    assertEquals(f.product, paid.purchaseHistory().getFirst().productId());
    assertTrue(paid.recentSales().isEmpty());
    f.orders.cancelOrder(card.getId());
    var refunded = f.tx.read(() -> signals.collect(f.shoppers.optional(), eligible, f.clock.instant()));
    assertTrue(refunded.purchaseHistory().isEmpty());
  }

  @Test
  void activityUsesRecentUniqueEventsForCandidates() {
    var f = new BackendFixture();
    event(f, "VIEW");
    f.clock.advance(Duration.ofDays(8));
    event(f, "CLICK");
    event(f, "CLICK");
    event(f, "IMPRESSION");
    var signals = new RecommendationSignals(f.events, f.orderRows, f.profiles, () -> null);
    var allowed = Set.of(f.product);
    var result = f.tx.read(() -> signals.collect(f.shoppers.optional(), allowed, f.clock.instant()));
    assertEquals(Map.of(f.product, 2), result.recentActivity());
    assertEquals(List.of("CLICK", "VIEW"),
        result.interactions().stream().map(interaction -> interaction.kind()).toList());
  }

  @Test
  void mergedGuestEventsRemainPersonalSignalsAcrossLoginsAndDeduplicateAcrossOwners() {
    var f = new BackendFixture();
    var signals = new RecommendationSignals(f.events, f.orderRows, f.profiles, () -> null);
    String otherProduct = f.addProduct("Other style", "Brand B");
    String otherCustomer = f.accounts.register("other-buyer@example.test", "password", "Other buyer", "0901000004").getId();
    f.identity.remove();
    var firstGuest = f.profileService.startProfile();
    f.profile.set(firstGuest.profileId());
    event(f, "CLICK");
    event(f, "VIEW");
    f.wishlists.addToWishlist(f.product);
    f.cart(1);
    f.identity.set(f.customer);
    f.profileService.mergeIntoCurrentUser(firstGuest.profileId());
    f.profile.remove();
    var merged = f.tx.read(() -> signals.collect(f.shoppers.optional(), Set.of(f.product), f.clock.instant()));
    assertEquals(Set.of("CLICK", "VIEW", "FAVORITE", "ADD_TO_CART"),
        Set.copyOf(merged.interactions().stream().map(interaction -> interaction.kind()).toList()));
    assertEquals(4, merged.interactions().size());

    f.identity.remove();
    var secondGuest = f.profileService.startProfile();
    f.profile.set(secondGuest.profileId());
    event(f, "CLICK");
    f.wishlists.addToWishlist(otherProduct);
    f.identity.set(f.customer);
    f.profileService.mergeIntoCurrentUser(secondGuest.profileId());
    f.profile.remove();
    event(f, "VIEW");
    var returning = f.tx.read(() -> signals.collect(f.shoppers.optional(), Set.of(f.product, otherProduct), f.clock.instant()));
    assertEquals(5, returning.interactions().size());
    assertTrue(returning.interactions().stream().anyMatch(interaction ->
        interaction.productId().equals(otherProduct) && interaction.kind().equals("FAVORITE")));
    // The original event provenance and profile-to-account association remain persisted.
    assertEquals(f.customer, f.tx.read(() -> f.profiles.getById(firstGuest.profileId()).getMergedInto()));
    assertTrue(f.tx.read(() -> f.events.findAll().stream().anyMatch(event ->
        event.getOwnerKey().equals("profile:" + firstGuest.profileId()))));

    f.identity.set(otherCustomer);
    assertTrue(f.tx.read(() -> signals.collect(f.shoppers.optional(), Set.of(f.product), f.clock.instant())).interactions().isEmpty());
    f.identity.remove();
    f.profile.set(f.profileService.startProfile().profileId());
    assertTrue(f.tx.read(() -> signals.collect(f.shoppers.optional(), Set.of(f.product), f.clock.instant())).interactions().isEmpty());
    f.identity.set(f.customer);
    f.profile.remove();
    assertEquals(returning.interactions(), f.tx.read(() ->
        signals.collect(f.shoppers.optional(), Set.of(f.product, otherProduct), f.clock.instant())).interactions());
  }

  @Test
  void externalProviderCanRetrieveBeyondTheRulesPoolAndCannotAddAnIneligibleItem() {
    var f = new BackendFixture();
    String match = "zzz-retrieved";
    f.tx.run(() -> {
      var category = f.categories.getById(f.category);
      for (int index = 0; index <= 200; index++) {
        String id = index == 200 ? match : "extra-%03d".formatted(index);
        var variant = new Product.ImportedVariant(id + "-sku", "M", "White", 1);
        f.products.insert(Product.importActive(id, "Cotton shirt", "Shirt", "Demo", category,
            Money.of(100000), List.of(variant), List.of()));
      }
    });
    var signals = new RecommendationSignals(f.events, f.orderRows, f.profiles, () -> null);
    var service = new RecommendationService(f.products, f.orderRows, f.behaviors, f.recommendationRows,
        f.tx, f.shoppers, context -> {
          assertEquals(200, context.candidates().size());
          assertTrue(context.candidates().stream().noneMatch(candidate -> match.equals(candidate.productId())));
          assertTrue(context.catalog().eligibleProductIds().contains(match));
          assertEquals("Cotton shirt", context.catalog().metadata().get(match).name());
          return new RecommendationResult("1.2.0", List.of(
              new RecommendationResult.Item("ineligible", 1, "POPULAR"),
              new RecommendationResult.Item(match, 0.5, "CONTENT_MATCH")), null, 1);
        }, f.clock, signals);
    var result = service.recommend(RecommendationPlacement.HOME, null, 2);
    assertEquals(List.of(match), result.items().stream().map(item -> item.product().getId()).toList());
  }

  private static void deliver(BackendFixture f) {
    f.cart(1);
    var order = f.place(PaymentMethod.COD);
    f.identity.set(f.staff);
    f.orders.createShipment(order.getId());
    f.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED);
    f.identity.set(f.customer);
  }

  private static void event(BackendFixture f, String type) {
    f.tracking.record(new EventCommand(
        UUID.randomUUID().toString(), type, f.product, null, f.clock.instant(), null));
  }

  private static CurrentProfile session(Instant started) {
    return new CurrentProfile() {
      @Override public String profileId() { return null; }
      @Override public Instant sessionStartedAt() { return started; }
    };
  }
}

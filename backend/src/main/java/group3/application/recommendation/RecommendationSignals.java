package group3.application.recommendation;

import group3.application.port.persistence.Repository;
import group3.application.port.recommendation.RecommendationContext.Interaction;
import group3.application.port.recommendation.RecommendationContext.PurchaseDay;
import group3.application.port.recommendation.RecommendationContext.PurchasedProduct;
import group3.application.port.recommendation.RecommendationContext.Signals;
import group3.application.port.recommendation.RecommendationSignalReader;
import group3.application.port.security.CurrentProfile;
import group3.application.profile.Shopper;
import group3.domain.order.Order;
import group3.domain.profile.VisitorProfile;
import group3.domain.tracking.EventType;
import group3.domain.tracking.InteractionEvent;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Tổng hợp lịch sử mua đã xác nhận và mức quan tâm gần đây cho nhà cung cấp HTTP. */
public final class RecommendationSignals {
  private static final ZoneId STORE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final Set<EventType> ENGAGEMENT =
      Set.of(EventType.CLICK, EventType.VIEW, EventType.FAVORITE, EventType.ADD_TO_CART);
  private record Activity(String owner, String product, EventType type, LocalDate day) {}
  private record Sale(String customer, String product, LocalDate day) {}
  private record ActivitySummary(List<Interaction> history, Map<String, Integer> totals) {}

  private final Repository<InteractionEvent> events;
  private final Repository<Order> orders;
  private final Repository<VisitorProfile> profiles;
  private final CurrentProfile sessions;

  public RecommendationSignals(
      Repository<InteractionEvent> events, Repository<Order> orders,
      Repository<VisitorProfile> profiles, CurrentProfile sessions) {
    this.events = events;
    this.orders = orders;
    this.profiles = profiles;
    this.sessions = sessions;
  }

  Signals collect(Optional<Shopper> shopper, Set<String> eligible, Instant now) {
    String customerId = shopper.filter(value -> !value.isAnonymous())
        .map(value -> value.customer().getId()).orElse(null);
    Instant sessionStart = customerId == null ? null : sessions.sessionStartedAt();
    Instant window = now.minus(Duration.ofDays(7));
    Map<LocalDate, Set<String>> baskets = new TreeMap<>(Comparator.reverseOrder());
    Map<String, Integer> sales = new HashMap<>();
    Set<Sale> counted = new HashSet<>();
    boolean returning = false;
    if (events instanceof RecommendationSignalReader reader) {
      for (var purchase : reader.purchases(customerId, now)) {
        baskets.computeIfAbsent(day(purchase.placedAt()), unused -> new TreeSet<>()).add(purchase.productId());
        returning |= sessionStart != null && purchase.placedAt().isBefore(sessionStart);
      }
      reader.recentSales(window, now).forEach((id, count) -> { if (eligible.contains(id)) sales.put(id, count); });
    } else for (Order order : orders.findAll()) {
      Instant placed = order.getCreatedAt();
      if (!order.isConfirmedPurchase() || placed.isAfter(now)) continue;
      String buyer = order.getCustomer().getId();
      boolean own = buyer.equals(customerId);
      if (!own && placed.isBefore(window)) continue;
      LocalDate purchasedOn = day(placed);
      if (own) returning |= sessionStart != null && placed.isBefore(sessionStart);
      for (var item : order.getItems()) {
        String product = item.getVariant().getProduct().getId();
        if (own) baskets.computeIfAbsent(purchasedOn, unused -> new TreeSet<>()).add(product);
        if (order.isSettledPurchase() && !placed.isBefore(window) && eligible.contains(product)
            && counted.add(new Sale(buyer, product, purchasedOn))) {
          sales.merge(product, 1, Integer::sum);
        }
      }
    }
    List<PurchaseDay> purchaseDays = baskets.entrySet().stream().limit(8)
        .map(entry -> new PurchaseDay(entry.getKey(), entry.getValue().stream().limit(20).toList()))
        .toList();
    LocalDate observed = day(now);
    int purchaseDays365 = (int) baskets.keySet().stream()
        .filter(purchasedOn -> !purchasedOn.isBefore(observed.minusDays(365))).count();
    Map<String, LocalDate> lastPurchase = new HashMap<>();
    Map<String, Integer> purchaseCounts = new HashMap<>();
    baskets.forEach((purchasedOn, articles) -> articles.forEach(article -> {
      lastPurchase.putIfAbsent(article, purchasedOn);
      purchaseCounts.merge(article, 1, Integer::sum);
    }));
    List<PurchasedProduct> purchaseHistory = lastPurchase.entrySet().stream()
        .map(entry -> new PurchasedProduct(entry.getKey(), entry.getValue(), purchaseCounts.get(entry.getKey())))
        .sorted(Comparator.comparing(PurchasedProduct::latestDay).reversed()
            .thenComparing(Comparator.comparingInt(PurchasedProduct::purchaseDays).reversed())
            .thenComparing(PurchasedProduct::productId))
        .toList();
    ActivitySummary activity = recentActivity(interactionOwners(shopper), eligible, window, now);
    return new Signals(observed, returning, purchaseDays, activity.history(), sales, activity.totals(),
        purchaseDays365, purchaseHistory);
  }

  /** A signed-in customer also owns events from every previously merged visitor profile. */
  private Set<String> interactionOwners(Optional<Shopper> shopper) {
    if (shopper.isEmpty()) return Set.of();
    Shopper current = shopper.get();
    if (current.isAnonymous()) return Set.of(current.ownerKey());
    Set<String> owners = new HashSet<>();
    owners.add(current.ownerKey());
    String customerId = current.customer().getId();
    profiles.findAll().stream()
        .filter(profile -> customerId.equals(profile.getMergedInto()))
        .map(profile -> Shopper.profileKey(profile.getId()))
        .forEach(owners::add);
    return owners;
  }

  private ActivitySummary recentActivity(Set<String> owners, Set<String> eligible, Instant window, Instant now) {
    if (events instanceof RecommendationSignalReader reader) {
      var activity = reader.recentActivity(owners, window, now);
      Map<String,Integer> filtered = new HashMap<>();
      activity.totals().forEach((id, count) -> { if (eligible.contains(id)) filtered.put(id,count); });
      return new ActivitySummary(activity.history(), filtered);
    }
    Instant profileCutoff = now.minus(Duration.ofDays(30));
    Set<Activity> seen = new HashSet<>();
    Map<Activity, Instant> history = new HashMap<>();
    Map<String, Integer> weights = new HashMap<>();
    for (InteractionEvent event : events.findAll()) {
      Instant at = event.getOccurredAt();
      EventType type = event.getType();
      String product = event.getProductId();
      if (at.isBefore(profileCutoff) || at.isAfter(now) || !ENGAGEMENT.contains(type)) continue;
      Activity key = new Activity(event.getOwnerKey(), product, type, day(at));
      if (owners.contains(key.owner())) {
        // The same action on a given article/day remains one personal signal across guest and account owners.
        history.merge(new Activity(null, product, type, day(at)), at,
            (left, right) -> left.isAfter(right) ? left : right);
      }
      if (!at.isBefore(window) && eligible.contains(product) && seen.add(key)) {
        weights.merge(product, type.getWeight(), Integer::sum);
      }
    }
    var recent = history.entrySet().stream()
        .sorted(Map.Entry.<Activity, Instant>comparingByValue().reversed()
            .thenComparing(entry -> entry.getKey().product())
            .thenComparing(entry -> entry.getKey().type()))
        .limit(80)
        .map(entry -> new Interaction(entry.getKey().product(), entry.getKey().day(), entry.getKey().type().name()))
        .toList();
    return new ActivitySummary(recent, weights);
  }

  private static LocalDate day(Instant at) {
    return at.atZone(STORE_ZONE).toLocalDate();
  }

  Map<String,Integer> indexedBoughtTogether(String anchorId) {
    return events instanceof RecommendationSignalReader reader ? reader.boughtTogether(anchorId) : null;
  }
}

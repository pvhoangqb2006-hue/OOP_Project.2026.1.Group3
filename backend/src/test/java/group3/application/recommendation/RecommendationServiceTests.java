package group3.application.recommendation;

import group3.support.fixture.BackendFixture;
import group3.application.port.recommendation.RecommendationContext;
import group3.application.port.recommendation.RecommendationException;
import group3.application.port.recommendation.RecommendationProvider;
import group3.application.port.recommendation.RecommendationResult;
import group3.application.tracking.TrackingService.EventCommand;
import group3.domain.recommendation.RecommendationPlacement;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.ValidationException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Điều phối gợi ý: kiểm tra kết quả, phương án dự phòng, tạm ngừng gọi khi lỗi liên tiếp và bản ghi kiểm tra. */
class RecommendationServiceTests {
  @Test
  void relatedExcludesAnchorAndPrefersSameCategoryAndBrand() {
    var f = new BackendFixture();
    String sameBrand = f.addProduct("Same brand", "Brand A");
    String otherBrand = f.addProduct("Other brand", "Brand Z");
    var result = f.recommendations().recommend(RecommendationPlacement.RELATED, f.product, 5);
    var ids = result.items().stream().map(r -> r.product().getId()).toList();
    assertEquals(List.of(sameBrand, otherBrand), ids);
    assertFalse(result.isFallback());
    assertEquals(RuleBasedRecommendationProvider.VERSION, result.componentVersion());
    assertEquals("SIMILAR_CATEGORY", result.items().getFirst().reasonCode());
    var record = f.tx.read(() -> f.recommendationRows.getById(result.requestId()));
    assertEquals(ids, record.getProductIds());
    assertThrows(
        NotFoundException.class,
        () -> f.recommendations().recommend(RecommendationPlacement.RELATED, "missing", 5));
    assertThrows(
        ValidationException.class,
        () -> f.recommendations().recommend(RecommendationPlacement.HOME, null, 0));
  }

  @Test
  void relatedFallbackGraduallyFavorsInterestsAfterDistinctInteractions() {
    var anchor = new RecommendationContext.Candidate("anchor", "tops", "Brand A",
        java.math.BigDecimal.valueOf(200000), 0);
    var related = new RecommendationContext.Candidate("related", "tops", "Brand A", anchor.price(), 0);
    var personal = new RecommendationContext.Candidate("personal", "shoes", "Brand B", anchor.price(), 0);
    var provider = new RuleBasedRecommendationProvider();
    double previousGap = Double.NEGATIVE_INFINITY;
    for (int count = 0; count <= 4; count++) {
      var recent = new ArrayList<String>();
      recent.add(anchor.productId());
      for (int i = 0; i < count; i++) recent.add("visited-" + i);
      var context = new RecommendationContext("request", RecommendationPlacement.RELATED, "shopper", anchor,
          List.of(), recent, List.of("shoes"), List.of("brand b"), Map.of(), List.of(related, personal), 2);
      var ranked = provider.recommend(context).items();
      double personalScore = ranked.stream().filter(item -> item.productId().equals("personal")).findFirst().orElseThrow().score();
      double relatedScore = ranked.stream().filter(item -> item.productId().equals("related")).findFirst().orElseThrow().score();
      double gap = personalScore - relatedScore;
      assertTrue(gap > previousGap);
      previousGap = gap;
      if (count == 0) assertEquals("related", ranked.getFirst().productId());
      if (count >= 3) assertEquals("personal", ranked.getFirst().productId());
    }
  }

  @Test
  void personalizedFallbackIncreasesInterestWeightAsTheShopperBrowses() {
    var price = java.math.BigDecimal.valueOf(200000);
    var popular = new RecommendationContext.Candidate("popular", "tops", "Brand A", price, 1000);
    var personal = new RecommendationContext.Candidate("personal", "shoes", "Brand B", price, 10);
    var provider = new RuleBasedRecommendationProvider();
    double previousGap = Double.NEGATIVE_INFINITY;
    for (int count = 0; count <= 4; count++) {
      var recent = new ArrayList<String>();
      for (int i = 0; i < count; i++) recent.add("visited-" + i);
      var context = new RecommendationContext("request", RecommendationPlacement.PERSONALIZED, "shopper", null,
          List.of(), recent, List.of("shoes"), List.of("brand b"), Map.of(), List.of(popular, personal), 2);
      var ranked = provider.recommend(context).items();
      double personalScore = ranked.stream().filter(item -> item.productId().equals("personal")).findFirst().orElseThrow().score();
      double popularScore = ranked.stream().filter(item -> item.productId().equals("popular")).findFirst().orElseThrow().score();
      assertTrue(personalScore - popularScore > previousGap);
      previousGap = personalScore - popularScore;
      if (count == 0) assertEquals("popular", ranked.getFirst().productId());
      if (count >= 3) assertEquals("personal", ranked.getFirst().productId());
    }
  }

  @Test
  void providerErrorsAndUnknownProductsFallBackToRules() {
    var f = new BackendFixture();
    String other = f.addProduct("Other", "Brand B");
    RecommendationProvider broken =
        context -> {
          throw new RecommendationException("TIMEOUT");
        };
    var timedOut = f.recommendations(broken).recommend(RecommendationPlacement.HOME, null, 5);
    assertEquals("TIMEOUT", timedOut.fallbackReason());
    assertEquals(2, timedOut.items().size());
    RecommendationProvider bogus =
        context ->
            new RecommendationResult(
                "1.0.0",
                List.of(new RecommendationResult.Item("ghost", 1.0, "X"),
                    new RecommendationResult.Item(other, Double.NaN, "X")),
                null,
                3);
    var invalid = f.recommendations(bogus).recommend(RecommendationPlacement.HOME, null, 5);
    assertEquals("EMPTY_RESULT", invalid.fallbackReason());
    RecommendationProvider good =
        context ->
            new RecommendationResult(
                "1.2.0",
                List.of(
                    new RecommendationResult.Item("ghost", 9.0, "SIMILAR_STYLE"),
                    new RecommendationResult.Item(other, 5.0, "SIMILAR_STYLE"),
                    new RecommendationResult.Item(other, 4.0, "DUPLICATE"),
                    new RecommendationResult.Item(f.product, 1.0, "bad code")),
                null,
                7);
    var ranked = f.recommendations(good).recommend(RecommendationPlacement.HOME, null, 5);
    assertNull(ranked.fallbackReason());
    assertEquals("1.2.0", ranked.componentVersion());
    assertEquals(List.of(other, f.product), ranked.items().stream().map(r -> r.product().getId()).toList());
    assertEquals(List.of("SIMILAR_STYLE", "RECOMMENDED"), ranked.items().stream().map(r -> r.reasonCode()).toList());
  }

  @Test
  void repeatedFailuresOpenTheCircuitUntilCooldownEnds() {
    var f = new BackendFixture();
    var calls = new AtomicInteger();
    RecommendationProvider failing =
        context -> {
          calls.incrementAndGet();
          throw new IllegalStateException("down");
        };
    var service = f.recommendations(failing);
    for (int i = 0; i < 3; i++)
      assertEquals("UNAVAILABLE", service.recommend(RecommendationPlacement.HOME, null, 3).fallbackReason());
    assertEquals("CIRCUIT_OPEN", service.recommend(RecommendationPlacement.HOME, null, 3).fallbackReason());
    assertEquals(3, calls.get());
    f.clock.advance(Duration.ofSeconds(31));
    service.recommend(RecommendationPlacement.HOME, null, 3);
    assertEquals(4, calls.get());
  }

  @Test
  void homepagePopularityUsesGlobalContextAndPersonalizedKeepsShopperContext() {
    var f = new BackendFixture();
    String other = f.addProduct("Other", "Brand B");
    f.cart(1);
    f.tracking.record(new EventCommand(UUID.randomUUID().toString(), "VIEW", other, null,
        f.clock.instant(), 10L));
    var captured = new AtomicReference<RecommendationContext>();
    var service = f.recommendations(context -> {
      captured.set(context);
      return new RuleBasedRecommendationProvider().recommend(context);
    });
    var popular = service.recommendForHome(RecommendationPlacement.HOME, 30, Set.of(other));
    assertEquals(List.of(other), popular.items().stream().map(r -> r.product().getId()).toList());
    assertEquals(30, captured.get().limit());
    assertNull(captured.get().subjectId());
    assertTrue(captured.get().cartProductIds().isEmpty());
    assertTrue(captured.get().recentProductIds().isEmpty());
    assertTrue(captured.get().preferredCategoryIds().isEmpty());
    assertNotNull(f.tx.read(() -> f.recommendationRows.getById(popular.requestId()).getOwnerKey()));

    service.recommendForHome(RecommendationPlacement.PERSONALIZED, 30, Set.of(other));
    assertNotNull(captured.get().subjectId());
    assertTrue(captured.get().recentProductIds().contains(other));
    assertEquals(List.of(other), captured.get().candidates().stream()
        .map(RecommendationContext.Candidate::productId).toList());
  }

  @Test
  void productRecommendationsRankDistinctInStockFamiliesByScore() {
    var f = new BackendFixture();
    String anchorColor = f.addProduct("Anchor color", "Brand A");
    String firstColor = f.addProduct("First color", "Brand A");
    String popularColor = f.addProduct("Popular color", "Brand A");
    String otherStyle = f.addProduct("Other style", "Brand A");
    f.tx.run(() -> f.products.getById(popularColor).recordSale(20));
    var service = f.recommendations(context -> {
      assertEquals(30, context.limit());
      assertEquals(f.product, context.anchor().productId());
      assertEquals(Set.of(popularColor, otherStyle), context.candidates().stream()
          .map(RecommendationContext.Candidate::productId).collect(java.util.stream.Collectors.toSet()));
      return new RecommendationResult("1.0.0", List.of(
          new RecommendationResult.Item(popularColor, 0.2, "SIMILAR_CATEGORY"),
          new RecommendationResult.Item(anchorColor, 1.0, "SIMILAR_CATEGORY"),
          new RecommendationResult.Item(otherStyle, 0.9, "SIMILAR_CATEGORY")), null, 3);
    });
    var result = service.recommendForProduct(f.product, 30, Map.of(
        f.product, "anchor", anchorColor, "anchor", firstColor, "style", popularColor, "style",
        otherStyle, "other"));
    var ids = result.items().stream().map(item -> item.product().getId()).toList();
    assertEquals(List.of(otherStyle, popularColor), ids);
    assertEquals(ids, f.tx.read(() -> f.recommendationRows.getById(result.requestId()).getProductIds()));
  }

  @Test
  void contextCarriesCartBehaviorAndExcludesCartItems() {
    var f = new BackendFixture();
    String other = f.addProduct("Other", "Brand B");
    f.cart(1);
    f.tracking.record(
        new EventCommand(UUID.randomUUID().toString(), "VIEW", other, null, f.clock.instant(), 10L));
    var captured = new AtomicReference<RecommendationContext>();
    RecommendationProvider spy =
        context -> {
          captured.set(context);
          return new RuleBasedRecommendationProvider().recommend(context);
        };
    var cart = f.recommendations(spy).recommend(RecommendationPlacement.CART, null, 5);
    var context = captured.get();
    assertEquals(List.of(f.product), context.cartProductIds());
    assertEquals(List.of(other, f.product), context.recentProductIds());
    assertTrue(context.preferredCategoryIds().contains(f.category));
    assertNotNull(context.subjectId());
    assertFalse(context.subjectId().contains(f.customer));
    var candidates = new ArrayList<String>();
    context.candidates().forEach(c -> candidates.add(c.productId()));
    assertEquals(List.of(other), candidates);
    assertEquals(List.of(other), cart.items().stream().map(r -> r.product().getId()).toList());
    f.identity.remove();
    var anonymous = f.recommendations(spy).recommend(RecommendationPlacement.PERSONALIZED, null, 5);
    assertNull(captured.get().subjectId());
    assertEquals(2, anonymous.items().size());
  }
}

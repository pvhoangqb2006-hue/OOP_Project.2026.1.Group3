package group3.web.catalog;

import static org.junit.jupiter.api.Assertions.*;

import group3.FashionStoreApplication;
import group3.application.catalog.CatalogService;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.recommendation.RecommendationService;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.Product.ImportedVariant;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.shared.money.Money;
import group3.web.catalog.recommendation.PopularNextPurchaseStrategy;
import group3.web.catalog.recommendation.RecommendationRail;
import group3.web.catalog.recommendation.RecommendationStrategy;
import group3.web.catalog.recommendation.RelatedPicksStrategy;
import group3.web.catalog.recommendation.SameCategoryStrategy;
import group3.web.catalog.recommendation.SameColorStrategy;
import group3.web.catalog.recommendation.SimilarPriceStyleStrategy;
import group3.web.tracking.StorefrontTracking;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
    classes = FashionStoreApplication.class,
    properties = {"logging.level.root=WARN"})
class RecommendationStrategyTest {
  @Autowired private UnitOfWork tx;
  @Autowired private Repository<Category> categories;
  @Autowired private Repository<Product> products;
  @Autowired private CatalogService catalog;
  @Autowired private RecommendationService recommendations;
  @Autowired private StorefrontTracking tracking;

  @Test
  void defaultStrategiesProvideFiveDistinctRailsAndExcludeAnchor() {
    List<RecommendationStrategy> defaults = RecommendationStrategy.defaultProductDetailStrategies();
    assertEquals(5, defaults.size());

    String run = UUID.randomUUID().toString().substring(0, 8);
    String colorMatch = "Olive-" + run;
    String otherColor = "Chalk-" + run;

    String anchorId = "anchor-" + run;
    String sameCatId = "cat-peer-" + run;
    String sameColorOtherCatId = "color-peer-" + run;

    tx.run(() -> {
      Category mainCat = new Category("Knits-" + run);
      Category altCat = new Category("Coats-" + run);
      categories.insert(mainCat);
      categories.insert(altCat);

      products.insert(
          Product.importActive(
              anchorId,
              "Ribbed Sweater " + run,
              "Soft knit",
              "H&M",
              mainCat,
              Money.of(399000),
              List.of(
                  new ImportedVariant(anchorId + "-s", "S", colorMatch, 5),
                  new ImportedVariant(anchorId + "-m", "M", otherColor, 4)),
              List.of()));

      products.insert(
          Product.importActive(
              sameCatId,
              "Fine Cardigan " + run,
              "Relaxed fit",
              "H&M",
              mainCat,
              Money.of(429000),
              List.of(new ImportedVariant(sameCatId + "-m", "M", otherColor, 6)),
              List.of()));

      products.insert(
          Product.importActive(
              sameColorOtherCatId,
              "Wool Blend Coat " + run,
              "Tailored coat",
              "H&M",
              altCat,
              Money.of(899000),
              List.of(new ImportedVariant(sameColorOtherCatId + "-l", "L", colorMatch, 3)),
              List.of()));
    });

    ArticleDetailResponse anchor = ArticleDetailResponse.of(catalog.viewProductDetails(anchorId));
    SkuResponse selectedOlive = anchor.skus().getFirst();
    SkuResponse selectedChalk = anchor.skus().get(1);

    SameColorStrategy colorStrategy = new SameColorStrategy();
    assertEquals("More in " + colorMatch, colorStrategy.title(anchor, selectedOlive));
    assertEquals("More in " + otherColor, colorStrategy.title(anchor, selectedChalk));

    RecommendationRail oliveRail =
        colorStrategy.evaluate(anchor, selectedOlive, catalog, recommendations, tracking, 4);
    assertFalse(oliveRail.isEmpty());
    assertTrue(
        oliveRail.items().stream().anyMatch(c -> sameColorOtherCatId.equals(c.article().articleId())));
    assertTrue(oliveRail.items().stream().noneMatch(c -> anchorId.equals(c.article().articleId())));

    RecommendationRail sameCategoryRail =
        new SameCategoryStrategy()
            .evaluate(anchor, selectedOlive, catalog, recommendations, tracking, 4);
    assertTrue(
        sameCategoryRail.items().stream().anyMatch(c -> sameCatId.equals(c.article().articleId())));
    assertTrue(
        sameCategoryRail.items().stream().noneMatch(c -> anchorId.equals(c.article().articleId())));

    RecommendationRail popularNextRail =
        new PopularNextPurchaseStrategy()
            .evaluate(anchor, selectedOlive, catalog, recommendations, tracking, 4);
    assertFalse(popularNextRail.isEmpty());
    assertTrue(
        popularNextRail.items().stream().noneMatch(c -> anchorId.equals(c.article().articleId())));

    RecommendationRail similarRail =
        new SimilarPriceStyleStrategy()
            .evaluate(anchor, selectedOlive, catalog, recommendations, tracking, 4);
    assertTrue(
        similarRail.items().stream().anyMatch(c -> sameCatId.equals(c.article().articleId())));
    assertTrue(
        similarRail.items().stream().noneMatch(c -> anchorId.equals(c.article().articleId())));

    RecommendationRail relatedRail =
        new RelatedPicksStrategy()
            .evaluate(anchor, selectedOlive, catalog, recommendations, tracking, 4);
    assertTrue(
        relatedRail.items().stream().noneMatch(c -> anchorId.equals(c.article().articleId())));
  }
}

package group3.web.catalog;

import static org.junit.jupiter.api.Assertions.*;

import group3.application.catalog.CatalogDirectory;
import group3.application.catalog.CatalogDirectory.Branch;
import group3.application.catalog.CatalogDirectory.Entry;
import group3.web.catalog.taxonomy.CatalogNavigation;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CatalogTaxonomyTest {
  private static final Entry DRESS = new Entry("001", "0108775", "Ladieswear", "Ladieswear",
      "Garment Full body", "hm-type-56", "Dress", "HM+ Rose", "Solid",
      List.of("Black"), List.of("S", "M"), BigDecimal.valueOf(250000), null);
  private static final Entry PEER = new Entry("002", "0108775", "Ladieswear", "Ladieswear",
      "Garment Full body", "hm-type-56", "Dress", "HM+ Rose", "Stripe",
      List.of("Khaki green"), List.of("S"), BigDecimal.valueOf(250000), null);
  private static final Entry OTHER = new Entry("003", "0110065", "Baby/Children", "Kids & Baby",
      "Garment Full body", "hm-type-56", "Dress", "HM+ Rose", "Solid",
      List.of("Pink"), List.of("L"), BigDecimal.valueOf(150000), null);
  private final CatalogDirectory directory = new CatalogDirectory(List.of(DRESS, PEER, OTHER));
  private final CatalogNavigation menu = new CatalogNavigation(directory);

  @Test
  void usesExactParentPathsAndArticleCounts() {
    assertEquals(2, menu.departments().size());
    assertEquals(List.of("Ladies", "Kids & Baby"),
        menu.departments().stream().map(dept -> dept.link().label()).toList());
    var ladies = menu.departments().getFirst();
    assertEquals("Ladieswear", ladies.value());
    assertEquals(ladies.link(), menu.articlePath("001").getFirst());
    assertEquals(ladies.children(), menu.children(List.of(ladies.link())));
    assertEquals(1, ladies.count());
    assertEquals(List.of("001", "002"), directory.articleFamily("001").stream().map(Entry::id).toList());
    assertEquals(List.of("003"), directory.articleFamily("003").stream().map(Entry::id).toList());
    assertEquals("/shop?dept=Ladieswear", ladies.link().href());
    var type = ladies.children().getFirst().children().getFirst().children().getFirst();
    assertEquals(1, type.count());
    assertEquals("Dress", type.link().label());
    assertEquals("/shop?dept=Ladieswear&index=Ladieswear&group=Garment%20Full%20body&category=hm-type-56",
        type.link().href());
    assertEquals(type.link(), menu.articlePath("001").get(3));
    assertEquals("Stripe · Khaki green", menu.appearance("002"));
    assertEquals("/shop?dept=Baby%2FChildren&index=Kids%20%26%20Baby&group=Garment%20Full%20body"
        + "&category=hm-type-56&style=HM%2B%20Rose", menu.articlePath("003").getLast().href());
  }

  @Test
  void keepsOneRankedArticlePerCodeAndExcludesAllColorsOfTheAnchor() {
    var ranked = List.of("002", "001", "003");
    assertEquals(List.of("002", "003"), menu.distinctRecommendations(ranked, id -> id, null, 4));
    assertEquals(List.of("003"), menu.distinctRecommendations(ranked, id -> id, "001", 4));
    assertEquals(List.of("002"), menu.distinctRecommendations(List.of("001", "002"), id -> id, null, 4));
  }

  @Test
  void recommendationsRespectTheArticleAlreadyShownOnTheCatalogPage() {
    menu.registerDisplayed("001");
    assertEquals(List.of("003", "001"),
        menu.distinctRecommendations(List.of("002", "003", "001"), id -> id, null, 4));
  }

  @Test
  void narrowsPatternsColorsAndSizesWithinTheSelectedType() {
    var options = menu.options(Map.of("dept", "Ladieswear", "category", "hm-type-56",
        "style", "HM+ Rose", "pattern", "Stripe"));
    assertEquals(List.of("HM+ Rose"), options.styles());
    assertEquals(List.of("Solid", "Stripe"), options.patterns());
    assertEquals(List.of("Khaki green"), options.colors());
    assertEquals(List.of("S"), options.sizes());
    var branch = new Branch("Ladieswear", "Ladieswear", "Garment Full body", "HM+ Rose", "Solid");
    assertEquals(Set.of("001"), directory.select(branch).articleIds());
    assertTrue(directory.select(new Branch("Ladieswear", "Kids & Baby", null, null, null))
        .articleIds().isEmpty());
    assertNotEquals(directory.select(branch).fingerprint(),
        new CatalogDirectory(List.of(PEER, OTHER)).select(branch).fingerprint());
  }
}

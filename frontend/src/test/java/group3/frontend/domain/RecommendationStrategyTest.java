package group3.frontend.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import group3.frontend.api.ApiClient;
import group3.frontend.api.CatalogApi;
import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.api.dto.CatalogDtos.Sku;
import group3.frontend.api.dto.Money;
import group3.frontend.domain.recommendation.PopularNextPurchaseStrategy;
import group3.frontend.domain.recommendation.RecommendationRailResult;
import group3.frontend.domain.recommendation.RecommendationStrategy;
import group3.frontend.domain.recommendation.RelatedPicksStrategy;
import group3.frontend.domain.recommendation.SameCategoryStrategy;
import group3.frontend.domain.recommendation.SameColorStrategy;
import group3.frontend.domain.recommendation.SimilarPriceStyleStrategy;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecommendationStrategyTest {
  private HttpServer server;
  private CatalogApi catalogApi;
  private final List<String> recordedRequests = new CopyOnWriteArrayList<>();

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/api/v1/catalog/articles", this::handleCatalog);
    server.start();
    ApiClient client = new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
    catalogApi = new CatalogApi(client);
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void executesAllFiveStrategiesExcludesAnchorAndRespondsToColorSelection() throws Exception {
    Sku blackSku = new Sku("sku-b", "M", "Black", new Money("149000.00", "VND"), "IN_STOCK", 10);
    Sku whiteSku = new Sku("sku-w", "L", "White", new Money("149000.00", "VND"), "IN_STOCK", 10);
    ArticleDetail anchor = new ArticleDetail(
        "anchor-1",
        "Anchor Shirt",
        "Cotton",
        null,
        new Money("149000.00", "VND"),
        "IN_STOCK",
        true,
        List.of(blackSku, whiteSku),
        "Demo",
        new Category("cat-1", "Shirts"),
        List.of());

    List<RecommendationStrategy> defaults = RecommendationStrategy.defaultProductDetailStrategies();
    assertEquals(5, defaults.size());

    RelatedPicksStrategy related = new RelatedPicksStrategy();
    RecommendationRailResult relatedRes = related.fetch(anchor, blackSku, catalogApi, 6);
    assertEquals("req-rel-1", relatedRes.requestId());
    assertEquals(1, relatedRes.items().size());
    assertEquals("art-2", relatedRes.items().getFirst().articleId());
    assertEquals("BOUGHT_TOGETHER", relatedRes.reasonByArticleId().get("art-2"));

    SameColorStrategy colorStrategy = new SameColorStrategy();
    assertTrue(colorStrategy.respondsToColorChange());
    assertEquals("Similar in color · Black", colorStrategy.title(anchor, blackSku));
    assertEquals("Similar in color · White", colorStrategy.title(anchor, whiteSku));
    RecommendationRailResult colorRes = colorStrategy.fetch(anchor, whiteSku, catalogApi, 6);
    assertEquals(1, colorRes.items().size());
    assertTrue(recordedRequests.stream().anyMatch(r -> r.contains("color=White")));

    SameCategoryStrategy catStrategy = new SameCategoryStrategy();
    assertFalse(catStrategy.respondsToColorChange());
    assertEquals("More in Shirts", catStrategy.title(anchor, blackSku));
    RecommendationRailResult catRes = catStrategy.fetch(anchor, blackSku, catalogApi, 6);
    assertEquals(1, catRes.items().size());

    PopularNextPurchaseStrategy popStrategy = new PopularNextPurchaseStrategy();
    RecommendationRailResult popRes = popStrategy.fetch(anchor, blackSku, catalogApi, 6);
    assertEquals(1, popRes.items().size());
    assertEquals("POPULAR", popRes.reasonByArticleId().get("art-global"));
    assertTrue(recordedRequests.stream().anyMatch(r -> r.contains("sort=BEST_SELLING")));

    SimilarPriceStyleStrategy simStrategy = new SimilarPriceStyleStrategy();
    RecommendationRailResult simRes = simStrategy.fetch(anchor, blackSku, catalogApi, 6);
    assertEquals(1, simRes.items().size());
    assertEquals("SIMILAR_CATEGORY", simRes.reasonByArticleId().get("art-sim"));
  }

  private void handleCatalog(HttpExchange exchange) throws IOException {
    String path = exchange.getRequestURI().getPath();
    String query = exchange.getRequestURI().getRawQuery();
    recordedRequests.add(path + (query == null ? "" : "?" + query));

    if (path.endsWith("/related")) {
      respond(
          exchange,
          200,
          """
          {
            "request_id":"req-rel-1","placement":"RELATED","model_version":"rules-1.0",
            "fallback":false,"fallback_reason":null,
            "items":[
              {"article":{"article_id":"anchor-1","title":"Anchor Shirt","image_url":null,"price":{"amount":"149000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true},"reason_code":"POPULAR"},
              {"article":{"article_id":"art-2","title":"Trousers","image_url":null,"price":{"amount":"299000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true},"reason_code":"BOUGHT_TOGETHER"}
            ]
          }
          """);
    } else if (path.endsWith("/similar")) {
      respond(
          exchange,
          200,
          """
          {
            "items":[
              {"article_id":"art-sim","title":"Linen Shirt","image_url":null,"price":{"amount":"159000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true}
            ],
            "next_cursor":null
          }
          """);
    } else if (query != null && query.contains("sort=BEST_SELLING") && query.contains("category=cat-1")) {
      // Return only the anchor in-category so PopularNextPurchaseStrategy exercises its global fallback.
      respond(
          exchange,
          200,
          """
          {
            "items":[
              {"article_id":"anchor-1","title":"Anchor Shirt","image_url":null,"price":{"amount":"149000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true}
            ],
            "next_cursor":null,"catalog_revision":"1"
          }
          """);
    } else if (query != null && query.contains("sort=BEST_SELLING")) {
      respond(
          exchange,
          200,
          """
          {
            "items":[
              {"article_id":"art-global","title":"Global Hit","image_url":null,"price":{"amount":"199000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true}
            ],
            "next_cursor":null,"catalog_revision":"1"
          }
          """);
    } else {
      respond(
          exchange,
          200,
          """
          {
            "items":[
              {"article_id":"anchor-1","title":"Anchor Shirt","image_url":null,"price":{"amount":"149000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true},
              {"article_id":"art-match","title":"Matched Piece","image_url":null,"price":{"amount":"189000.00","currency":"VND"},"price_kind":"FROM","availability":"IN_STOCK","purchasable":true}
            ],
            "next_cursor":null,"catalog_revision":"1"
          }
          """);
    }
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(status, bytes.length);
    try (var output = exchange.getResponseBody()) {
      output.write(bytes);
    }
  }
}

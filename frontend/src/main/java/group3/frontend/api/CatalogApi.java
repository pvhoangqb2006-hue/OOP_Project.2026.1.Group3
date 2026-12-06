package group3.frontend.api;

import group3.frontend.api.dto.CatalogDtos.ArticleDetail;
import group3.frontend.api.dto.CatalogDtos.ArticlePage;
import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.CatalogPage;
import group3.frontend.api.dto.CatalogDtos.CategoryPage;
import group3.frontend.api.dto.CatalogDtos.Recommendations;
import java.io.IOException;
import java.util.Objects;

public final class CatalogApi {
  private final ApiClient client;

  public CatalogApi(ApiClient client) {
    this.client = Objects.requireNonNull(client, "client");
  }

  public CatalogPage listArticles(String query, String cursor, int limit)
      throws IOException, InterruptedException {
    return listArticles(CatalogFilter.forQuery(query), cursor, limit);
  }

  public CatalogPage listArticles(CatalogFilter filter, String cursor, int limit)
      throws IOException, InterruptedException {
    StringBuilder path = new StringBuilder("catalog/articles?limit=").append(limit);
    if (filter != null) {
      appendParam(path, "q", filter.query());
      appendParam(path, "category", filter.categoryId());
      appendParam(path, "brand", filter.brand());
      if (filter.minPrice() != null) {
        path.append("&min_price=").append(ApiClient.encodeQuery(filter.minPrice().toPlainString()));
      }
      if (filter.maxPrice() != null) {
        path.append("&max_price=").append(ApiClient.encodeQuery(filter.maxPrice().toPlainString()));
      }
      appendParam(path, "size", filter.size());
      appendParam(path, "color", filter.color());
      appendParam(path, "sort", filter.sort());
    }
    if (cursor != null && !cursor.isBlank()) {
      path.append("&cursor=").append(ApiClient.encodeQuery(cursor));
    }
    return client.get(path.toString(), CatalogPage.class);
  }

  public ArticleDetail getArticle(String articleId) throws IOException, InterruptedException {
    return client.get(
        "catalog/articles/" + ApiClient.encodePathSegment(articleId), ArticleDetail.class);
  }

  public ArticlePage listSimilarArticles(String articleId)
      throws IOException, InterruptedException {
    return client.get(
        "catalog/articles/" + ApiClient.encodePathSegment(articleId) + "/similar",
        ArticlePage.class);
  }

  public Recommendations getRelatedRecommendations(String articleId, int limit)
      throws IOException, InterruptedException {
    return client.get(
        "catalog/articles/" + ApiClient.encodePathSegment(articleId) + "/related?limit=" + limit,
        Recommendations.class);
  }

  public CategoryPage listCategories() throws IOException, InterruptedException {
    return client.get("catalog/categories", CategoryPage.class);
  }

  public Recommendations getHomeRecommendations(int limit)
      throws IOException, InterruptedException {
    return client.get("recommendations/home?limit=" + limit, Recommendations.class);
  }

  public Recommendations getPersonalizedRecommendations(int limit)
      throws IOException, InterruptedException {
    return client.get("recommendations/personalized?limit=" + limit, Recommendations.class);
  }

  public Recommendations getCartRecommendations(int limit)
      throws IOException, InterruptedException {
    return client.get("recommendations/cart?limit=" + limit, Recommendations.class);
  }

  private static void appendParam(StringBuilder path, String name, String value) {
    if (value != null && !value.isBlank()) {
      path.append('&').append(name).append('=').append(ApiClient.encodeQuery(value.strip()));
    }
  }
}

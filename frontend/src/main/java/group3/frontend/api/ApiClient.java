package group3.frontend.api;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * HTTP client for the public Fashion Store API. A single client instance keeps the session cookies
 * issued by the backend for the lifetime of the desktop application.
 */
public final class ApiClient {
  private static final String API_PATH = "api/v1/";

  private final URI baseUri;
  private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
  private final HttpClient http;
  private final ObjectMapper json = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
  private volatile String csrfToken;

  public ApiClient(URI baseUri) {
    this.baseUri = normalizeBaseUri(baseUri);
    this.http = HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build();
  }

  public SessionResponse bootstrapSession() throws IOException, InterruptedException {
    HttpRequest request = HttpRequest.newBuilder(apiUri("session")).timeout(Duration.ofSeconds(10)).header("Accept", "application/json").POST(HttpRequest.BodyPublishers.noBody()).build();
    SessionResponse session = send(request, SessionResponse.class);
    csrfToken = session.csrfToken();
    return session;
  }

  public CatalogPage listArticles(String query, String cursor, int limit) throws IOException, InterruptedException {
    StringBuilder path = new StringBuilder("catalog/articles?limit=").append(limit);
    if (query != null && !query.isBlank()) {
      path.append("&q=").append(encode(query.strip()));
    }
    if (cursor != null && !cursor.isBlank()) {
      path.append("&cursor=").append(encode(cursor));
    }
    return get(path.toString(), CatalogPage.class);
  }

  public ArticleDetail getArticle(String articleId) throws IOException, InterruptedException {
    return get("catalog/articles/" + encodePathSegment(articleId), ArticleDetail.class);
  }

  public Recommendations getHomeRecommendations(int limit) throws IOException, InterruptedException {
    return get("recommendations/home?limit=" + limit, Recommendations.class);
  }

  public String csrfToken() {
    return csrfToken;
  }

  public URI baseUri() {
    return baseUri;
  }

  public List<HttpCookie> sessionCookies() {
    return cookies.getCookieStore().getCookies();
  }

  private <T> T get(String path, Class<T> responseType) throws IOException, InterruptedException {
    HttpRequest request = HttpRequest.newBuilder(apiUri(path)).timeout(Duration.ofSeconds(10)).header("Accept", "application/json").GET().build();
    return send(request, responseType);
  }

  private <T> T send(HttpRequest request, Class<T> responseType) throws IOException, InterruptedException {
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw apiException(response);
    }
    if (response.statusCode() == 204 || response.body().isBlank()) {
      throw new IOException("Backend returned an empty response where JSON was expected");
    }
    try {
      return json.readValue(response.body(), responseType);
    } catch (IOException exception) {
      throw new IOException("Backend returned an invalid " + responseType.getSimpleName(), exception);
    }
  }

  private ApiException apiException(HttpResponse<String> response) {
    String code = "HTTP_" + response.statusCode();
    String requestId = null;
    try {
      Problem problem = json.readValue(response.body(), Problem.class);
      if (problem.code() != null && !problem.code().isBlank()) {
        code = problem.code();
      }
      requestId = problem.requestId();
    } catch (IOException ignored) {
      // Keep the HTTP status as the explicit error when the server body is not a problem document.
    }
    return new ApiException(response.statusCode(), code, requestId);
  }

  private URI apiUri(String path) {
    return baseUri.resolve(API_PATH + path);
  }

  private static URI normalizeBaseUri(URI baseUri) {
    Objects.requireNonNull(baseUri, "baseUri");
    String scheme = baseUri.getScheme();
    if (!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
        || baseUri.getHost() == null
        || baseUri.getQuery() != null
        || baseUri.getFragment() != null) {
      throw new IllegalArgumentException("API base URL must be an absolute HTTP(S) URL");
    }
    String normalized = baseUri.toString();
    if (!normalized.endsWith("/")) {
      normalized += "/";
    }
    return URI.create(normalized);
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static String encodePathSegment(String value) {
    return encode(Objects.requireNonNull(value, "articleId")).replace("+", "%20");
  }

  public record SessionResponse(
      String sessionId, String csrfToken, boolean authenticated, String profileId) {}

  public record Money(String amount, String currency) {
    public String display() {
      if (amount == null) {
        return "Price unavailable";
      }
      BigDecimal value = new BigDecimal(amount);
      return String.format(Locale.forLanguageTag("vi-VN"), "%,.0f ₫", value);
    }
  }

  public record ArticleSummary(
      String articleId,
      String title,
      String imageUrl,
      Money price,
      String priceKind,
      String availability,
      boolean purchasable) {}

  public record CatalogPage(
      List<ArticleSummary> items, String nextCursor, String catalogRevision) {}

  public record Category(String categoryId, String name) {}

  public record Sku(
      String skuId,
      String size,
      String color,
      Money price,
      String availability,
      int availableQuantity) {}

  public record ArticleDetail(
      String articleId,
      String title,
      String description,
      String imageUrl,
      Money price,
      String availability,
      boolean purchasable,
      List<Sku> skus,
      String brand,
      Category category,
      List<String> images) {}

  public record RecommendationItem(ArticleSummary article, String reasonCode) {}

  public record Recommendations(
      String requestId,
      String placement,
      String modelVersion,
      boolean fallback,
      String fallbackReason,
      List<RecommendationItem> items) {}

  private record Problem(String code, String requestId) {}
}

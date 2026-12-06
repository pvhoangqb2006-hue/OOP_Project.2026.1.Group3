package group3.frontend.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import java.io.IOException;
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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ApiClient {
  private static final String API_PATH = "api/v1/";
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

  private final URI baseUri;
  private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
  private final HttpClient http;
  private final ObjectMapper json = new ObjectMapper()
      .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
      .setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL)
      .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
  private volatile String csrfToken;

  public ApiClient(URI baseUri) {
    this.baseUri = normalizeBaseUri(baseUri);
    this.http = HttpClient.newBuilder()
        .cookieHandler(cookies)
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();
  }

  public <T> T get(String path, Class<T> responseType) throws IOException, InterruptedException {
    return getWithResponse(path, responseType).body();
  }

  public <T> ApiResponse<T> getWithResponse(String path, Class<T> responseType)
      throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, false, Map.of()).GET().build();
    return send(request, responseType);
  }

  public <T> T postWithoutCsrf(String path, Object body, Class<T> responseType)
      throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, false, Map.of()).POST(jsonBody(body)).build();
    return send(request, responseType).body();
  }

  public <T> T post(String path, Object body, Class<T> responseType)
      throws IOException, InterruptedException {
    return post(path, body, responseType, Map.of());
  }

  public <T> T post(
      String path, Object body, Class<T> responseType, Map<String, String> extraHeaders)
      throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, true, extraHeaders).POST(jsonBody(body)).build();
    return send(request, responseType).body();
  }

  public void postNoContent(String path, Object body) throws IOException, InterruptedException {
    postNoContent(path, body, Map.of());
  }

  public void postNoContent(String path, Object body, Map<String, String> extraHeaders)
      throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, true, extraHeaders).POST(jsonBody(body)).build();
    sendNoContent(request);
  }

  public <T> ApiResponse<T> putWithResponse(
      String path, Object body, Class<T> responseType, Map<String, String> extraHeaders)
      throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, true, extraHeaders).PUT(jsonBody(body)).build();
    return send(request, responseType);
  }

  public <T> T patch(String path, Object body, Class<T> responseType)
      throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, true, Map.of()).method("PATCH", jsonBody(body)).build();
    return send(request, responseType).body();
  }

  public void patchNoContent(String path, Object body) throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, true, Map.of()).method("PATCH", jsonBody(body)).build();
    sendNoContent(request);
  }

  public <T> ApiResponse<T> deleteWithResponse(
      String path, Class<T> responseType, Map<String, String> extraHeaders)
      throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, true, extraHeaders).DELETE().build();
    return send(request, responseType);
  }

  public void deleteNoContent(String path) throws IOException, InterruptedException {
    deleteNoContent(path, Map.of());
  }

  public void deleteNoContent(String path, Map<String, String> extraHeaders)
      throws IOException, InterruptedException {
    HttpRequest request = requestBuilder(path, true, extraHeaders).DELETE().build();
    sendNoContent(request);
  }

  public void updateCsrfToken(String token) {
    this.csrfToken = token;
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

  public static String encodeQuery(String value) {
    return URLEncoder.encode(Objects.requireNonNull(value, "value"), StandardCharsets.UTF_8);
  }

  public static String encodePathSegment(String value) {
    return encodeQuery(Objects.requireNonNull(value, "segment")).replace("+", "%20");
  }

  private HttpRequest.Builder requestBuilder(
      String path, boolean includeCsrf, Map<String, String> extraHeaders) {
    HttpRequest.Builder builder = HttpRequest.newBuilder(apiUri(path))
        .timeout(REQUEST_TIMEOUT)
        .header("Accept", "application/json");
    if (includeCsrf && csrfToken != null && !csrfToken.isBlank()) {
      builder.header("X-CSRF-TOKEN", csrfToken);
    }
    if (extraHeaders != null) {
      extraHeaders.forEach(
          (name, value) -> {
            if (name != null && value != null) {
              builder.header(name, value);
            }
          });
    }
    return builder;
  }

  private HttpRequest.BodyPublisher jsonBody(Object body) throws IOException {
    if (body == null) {
      return HttpRequest.BodyPublishers.noBody();
    }
    byte[] payload = json.writeValueAsBytes(body);
    return HttpRequest.BodyPublishers.ofByteArray(payload);
  }

  private <T> ApiResponse<T> send(HttpRequest request, Class<T> responseType)
      throws IOException, InterruptedException {
    HttpRequest finalRequest = withJsonContentTypeIfBodyPresent(request);
    HttpResponse<String> response = http.send(finalRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw apiException(response);
    }
    if (response.statusCode() == 204 || response.body().isBlank()) {
      throw new IOException("Backend returned an empty response where JSON was expected");
    }
    try {
      T parsed = json.readValue(response.body(), responseType);
      return new ApiResponse<>(
          response.statusCode(), parsed, response.headers().firstValue("ETag"));
    } catch (IOException exception) {
      throw new IOException(
          "Backend returned an invalid " + responseType.getSimpleName(), exception);
    }
  }

  private void sendNoContent(HttpRequest request) throws IOException, InterruptedException {
    HttpRequest finalRequest = withJsonContentTypeIfBodyPresent(request);
    HttpResponse<String> response = http.send(finalRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw apiException(response);
    }
  }

  private static HttpRequest withJsonContentTypeIfBodyPresent(HttpRequest request) {
    boolean hasBody = request
        .bodyPublisher()
        .map(publisher -> publisher.contentLength() != 0)
        .orElse(false);
    if (!hasBody || request.headers().firstValue("Content-Type").isPresent()) {
      return request;
    }
    HttpRequest.Builder copy = HttpRequest.newBuilder(request.uri())
        .header("Content-Type", "application/json; charset=utf-8");
    request.timeout().ifPresent(copy::timeout);
    request
        .headers()
        .map()
        .forEach((name, values) -> values.forEach(value -> copy.header(name, value)));
    copy.method(
        request.method(), request.bodyPublisher().orElse(HttpRequest.BodyPublishers.noBody()));
    return copy.build();
  }

  private ApiException apiException(HttpResponse<String> response) {
    String code = "HTTP_" + response.statusCode();
    String detail = null;
    String requestId = null;
    boolean retryable = response.statusCode() == 503;
    try {
      Problem problem = json.readValue(response.body(), Problem.class);
      if (problem.code() != null && !problem.code().isBlank()) {
        code = problem.code();
      }
      detail = problem.detail();
      requestId = problem.requestId();
      if (problem.retryable() != null) {
        retryable = problem.retryable();
      }
    } catch (IOException ignored) {
    }
    return new ApiException(response.statusCode(), code, detail, requestId, retryable);
  }

  private URI apiUri(String path) {
    String normalized = path.startsWith("/") ? path.substring(1) : path;
    return baseUri.resolve(API_PATH + normalized);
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

  public record ApiResponse<T>(int statusCode, T body, Optional<String> etag) {
  }

  private record Problem(
      Integer status, String title, String detail, String code, String requestId, Boolean retryable) {
  }
}

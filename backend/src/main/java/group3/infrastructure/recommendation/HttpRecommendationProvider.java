package group3.infrastructure.recommendation;

import group3.application.port.recommendation.RecommendationContext;
import group3.application.port.recommendation.RecommendationContext.Candidate;
import group3.application.port.recommendation.RecommendationException;
import group3.application.port.recommendation.RecommendationProvider;
import group3.application.port.recommendation.RecommendationResult;
import group3.shared.json.Json;
import group3.shared.validation.Guard;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gọi thành phần gợi ý viết bằng Python qua HTTP/JSON. Giới hạn tổng thời gian chờ và kích thước phản hồi,
 * kiểm tra phiên bản cùng từng trường của kết quả; mọi sai lệch được báo bằng RecommendationException để
 * backend dùng phương án dự phòng.
 */
public final class HttpRecommendationProvider implements RecommendationProvider {
  // Kích thước phản hồi tối đa tính bằng byte.
  private static final int MAX_RESPONSE_BYTES = 64 * 1024;
  // Số sản phẩm tối đa chấp nhận trong một phản hồi.
  private static final int MAX_ITEMS = 200;
  // Mẫu phiên bản dạng MAJOR.MINOR hoặc MAJOR.MINOR.PATCH, có thể kèm hậu tố.
  private static final Pattern VERSION = Pattern.compile("(\\d{1,4})\\.\\d{1,4}(\\.\\d{1,4})?([-+][0-9A-Za-z.-]{1,20})?");
  // Mẫu mã lý do do thành phần trả về.
  private static final Pattern CODE = Pattern.compile("[A-Z_]{1,40}");

  // HTTP client dùng chung, có thời gian chờ kết nối.
  private final HttpClient client;
  // Địa chỉ endpoint gợi ý của thành phần Python.
  private final URI endpoint;
  // Tổng thời gian chờ một lần gọi, gồm cả đọc nội dung phản hồi.
  private final Duration timeout;
  private final Duration catalogSyncTimeout;
  // Phiên bản chính của hợp đồng mà backend hỗ trợ.
  private final int supportedMajorVersion;
  private volatile String acknowledgedCatalog;

  /**
   * Tạo client với địa chỉ endpoint, thời gian chờ kết nối, tổng thời gian chờ và phiên bản chính được hỗ trợ.
   */
  public HttpRecommendationProvider(
      URI endpoint, Duration connectTimeout, Duration timeout, int supportedMajorVersion) {
    this(endpoint, connectTimeout, timeout, timeout.multipliedBy(2), supportedMajorVersion);
  }

  public HttpRecommendationProvider(URI endpoint, Duration connectTimeout, Duration timeout,
                                    Duration catalogSyncTimeout, int supportedMajorVersion) {
    this.endpoint = Guard.notNull(endpoint, "Recommendation endpoint");
    this.timeout = Guard.notNull(timeout, "Timeout");
    this.catalogSyncTimeout = Guard.notNull(catalogSyncTimeout,"Catalog sync timeout");
    this.supportedMajorVersion = supportedMajorVersion;
    this.client =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Guard.notNull(connectTimeout, "Connect timeout"))
            .build();
  }

  /**
   * Gửi ngữ cảnh, chờ phản hồi trong thời gian cho phép rồi kiểm tra và chuyển thành kết quả.
   */
  @Override
  public RecommendationResult recommend(RecommendationContext context) {
    String catalogKey = context.catalog() == null ? null : context.catalog().cacheKey();
    boolean reference = catalogKey != null && catalogKey.equals(acknowledgedCatalog);
    long deadline = System.nanoTime() + (catalogKey != null && !reference ? catalogSyncTimeout : timeout).toNanos();
    HttpResponse<String> response = send(context, reference, deadline);
    if (reference && (response.statusCode() == 409 || response.statusCode() == 200 && !acknowledges(response, catalogKey))) {
      acknowledgedCatalog = null;
      response = send(context, false, System.nanoTime() + catalogSyncTimeout.toNanos());
    }
    if (response.statusCode() != 200) throw new RecommendationException("UNAVAILABLE");
    RecommendationResult result = parse(response.body());
    if (catalogKey != null && acknowledges(response, catalogKey)) acknowledgedCatalog = catalogKey;
    return result;
  }

  private static boolean acknowledges(HttpResponse<String> response, String key) {
    try {
      return Json.parse(response.body()) instanceof Map<?,?> body && key.equals(body.get("catalog_cache_key"));
    } catch (IllegalArgumentException ignored) { return false; }
  }

  private HttpResponse<String> send(RecommendationContext context, boolean reference, long deadline) {
    Duration remaining = Duration.ofNanos(deadline - System.nanoTime());
    if (remaining.isNegative() || remaining.isZero()) throw new RecommendationException("TIMEOUT");
    HttpRequest request =
        HttpRequest.newBuilder(endpoint)
            .timeout(remaining)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("X-Request-Id", context.requestId())
            .POST(HttpRequest.BodyPublishers.ofString(Json.write(body(context, reference))))
            .build();
    if (deadline <= System.nanoTime()) throw new RecommendationException("TIMEOUT");
    CompletableFuture<HttpResponse<String>> call =
        client.sendAsync(request, info -> new LimitedBody(MAX_RESPONSE_BYTES));
    HttpResponse<String> response;
    try {
      response = call.get(Math.max(1, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      call.cancel(true);
      throw new RecommendationException("TIMEOUT", e);
    } catch (InterruptedException e) {
      call.cancel(true);
      Thread.currentThread().interrupt();
      throw new RecommendationException("UNAVAILABLE", e);
    } catch (ExecutionException e) {
      Throwable cause = e.getCause();
      if (cause instanceof HttpTimeoutException) throw new RecommendationException("TIMEOUT", cause);
      if (cause instanceof ResponseTooLargeException)
        throw new RecommendationException("INVALID_RESPONSE", cause);
      throw new RecommendationException("UNAVAILABLE", cause);
    }
    return response;
  }

  /**
   * Dựng nội dung JSON gửi đi theo hợp đồng snake_case.
   */
  private static Map<String, Object> body(RecommendationContext context, boolean reference) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("request_id", context.requestId());
    body.put("placement", context.placement().name());
    body.put("subject_id", context.subjectId());
    body.put("anchor", context.anchor() == null ? null : candidate(context.anchor()));
    body.put("cart_product_ids", context.cartProductIds());
    body.put("recent_product_ids", context.recentProductIds());
    body.put("preferred_category_ids", context.preferredCategoryIds());
    body.put("preferred_brands", context.preferredBrands());
    body.put("bought_together", context.boughtTogether());
    body.put("candidates", context.candidates().stream().map(HttpRecommendationProvider::candidate).toList());
    body.put("limit", context.limit());
    if (context.signals() != null) {
      var signals = context.signals();
      body.put("signals", Map.of(
          "observed_on", signals.observedOn().toString(),
          "returning_customer", signals.returningCustomer(),
          "purchases", signals.purchases().stream()
              .map(day -> Map.of("day", day.day().toString(), "product_ids", day.productIds()))
              .toList(),
          "purchase_days_365", signals.purchaseDays365(),
          "purchase_history", signals.purchaseHistory().stream()
              .map(item -> Map.of("product_id", item.productId(), "latest_day", item.latestDay().toString(),
                  "purchase_days", item.purchaseDays()))
              .toList(),
          "interactions", signals.interactions().stream()
              .map(event -> Map.of("product_id", event.productId(), "day", event.day().toString(),
                  "kind", event.kind()))
              .toList(),
          "recent_sales", signals.recentSales(),
          "recent_activity", signals.recentActivity()));
    }
    if (context.catalog() != null) {
      if (reference) {
        body.put("catalog_ref", context.catalog().cacheKey());
        return body;
      }
      Map<String, Object> metadata = new LinkedHashMap<>();
      context.catalog().metadata().forEach((id, item) -> metadata.put(id, Map.of(
          "name", item.name(), "description", item.description(), "category", item.category(),
          "product_type_no", item.productTypeNo())));
      body.put("catalog", Map.of(
          "eligible_product_ids", context.catalog().eligibleProductIds(),
          "metadata", metadata));
      if (context.catalog().cacheKey() != null) body.put("catalog_key", context.catalog().cacheKey());
    }
    return body;
  }

  /**
   * Chuyển một ứng viên sang object JSON.
   */
  private static Map<String, Object> candidate(Candidate candidate) {
    Map<String, Object> value = new LinkedHashMap<>();
    value.put("product_id", candidate.productId());
    value.put("category_id", candidate.categoryId());
    value.put("brand", candidate.brand());
    value.put("price", candidate.price());
    value.put("sold_count", candidate.soldCount());
    return value;
  }

  /**
   * Đọc và kiểm tra phản hồi: phiên bản cùng major, danh sách sản phẩm hợp lệ và các trường tùy chọn đúng kiểu.
   */
  private RecommendationResult parse(String text) {
    Object root;
    try {
      root = Json.parse(text);
    } catch (IllegalArgumentException e) {
      throw new RecommendationException("INVALID_RESPONSE", e);
    }
    if (!(root instanceof Map<?, ?> map)) throw new RecommendationException("INVALID_RESPONSE");
    if (!(map.get("version") instanceof String version))
      throw new RecommendationException("INVALID_RESPONSE");
    Matcher matcher = VERSION.matcher(version);
    if (!matcher.matches()) throw new RecommendationException("INVALID_RESPONSE");
    if (Integer.parseInt(matcher.group(1)) != supportedMajorVersion)
      throw new RecommendationException("INCOMPATIBLE_VERSION");
    if (!(map.get("items") instanceof List<?> rawItems) || rawItems.size() > MAX_ITEMS)
      throw new RecommendationException("INVALID_RESPONSE");
    List<RecommendationResult.Item> items = new ArrayList<>();
    for (Object raw : rawItems) items.add(item(raw));
    Object reason = map.get("fallback_reason");
    if (reason != null && !(reason instanceof String code && CODE.matcher(code).matches()))
      throw new RecommendationException("INVALID_RESPONSE");
    Object fallback = map.get("fallback");
    if (fallback != null && !(fallback instanceof Boolean))
      throw new RecommendationException("INVALID_RESPONSE");
    String fallbackReason =
        reason != null ? (String) reason : Boolean.TRUE.equals(fallback) ? "COMPONENT_FALLBACK" : null;
    Object processing = map.get("processing_ms");
    long millis = 0;
    if (processing != null) {
      if (!(processing instanceof BigDecimal value) || value.signum() < 0)
        throw new RecommendationException("INVALID_RESPONSE");
      millis = value.min(BigDecimal.valueOf(Long.MAX_VALUE)).longValue();
    }
    return new RecommendationResult(version, items, fallbackReason, millis);
  }

  /**
   * Kiểm tra một phần tử kết quả gồm product_id, score hữu hạn và reason_code tùy chọn.
   */
  private static RecommendationResult.Item item(Object raw) {
    if (!(raw instanceof Map<?, ?> item)) throw new RecommendationException("INVALID_RESPONSE");
    if (!(item.get("product_id") instanceof String productId)
        || productId.isBlank()
        || productId.length() > 64) throw new RecommendationException("INVALID_RESPONSE");
    if (!(item.get("score") instanceof BigDecimal score))
      throw new RecommendationException("INVALID_RESPONSE");
    double value = score.doubleValue();
    if (!Double.isFinite(value)) throw new RecommendationException("INVALID_RESPONSE");
    Object reason = item.get("reason_code");
    if (reason != null && !(reason instanceof String code && CODE.matcher(code).matches()))
      throw new RecommendationException("INVALID_RESPONSE");
    return new RecommendationResult.Item(productId, value, (String) reason);
  }

  /**
   * Báo phản hồi vượt kích thước cho phép.
   */
  private static final class ResponseTooLargeException extends RuntimeException {
    // Phiên bản tuần tự hóa của lớp ngoại lệ.
    @java.io.Serial
    private static final long serialVersionUID = 1L;

    /**
     * Tạo ngoại lệ với thông báo cố định.
     */
    ResponseTooLargeException() {
      super("Recommendation response too large");
    }
  }

  /**
   * Bộ nhận nội dung phản hồi dừng ngay khi vượt giới hạn, tránh đọc dữ liệu quá lớn vào bộ nhớ.
   */
  private static final class LimitedBody implements HttpResponse.BodySubscriber<String> {
    // Số byte tối đa được nhận.
    private final int limit;
    // Bộ đệm nội dung đã nhận.
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    // Kết quả trả cho HttpClient khi đọc xong.
    private final CompletableFuture<String> result = new CompletableFuture<>();
    // Đăng ký nhận dữ liệu để yêu cầu thêm hoặc hủy.
    private Flow.Subscription subscription;

    /**
     * Tạo bộ nhận với giới hạn byte.
     */
    LimitedBody(int limit) {
      this.limit = limit;
    }

    /**
     * Trả kết quả đọc nội dung.
     */
    @Override
    public CompletionStage<String> getBody() {
      return result;
    }

    /**
     * Lưu đăng ký và yêu cầu lô dữ liệu đầu tiên.
     */
    @Override
    public void onSubscribe(Flow.Subscription value) {
      subscription = value;
      value.request(1);
    }

    /**
     * Ghi lô dữ liệu; hủy nhận khi tổng kích thước vượt giới hạn.
     */
    @Override
    public void onNext(List<ByteBuffer> buffers) {
      for (ByteBuffer buffer : buffers) {
        if (bytes.size() + buffer.remaining() > limit) {
          subscription.cancel();
          result.completeExceptionally(new ResponseTooLargeException());
          return;
        }
        byte[] chunk = new byte[buffer.remaining()];
        buffer.get(chunk);
        bytes.write(chunk, 0, chunk.length);
      }
      subscription.request(1);
    }

    /**
     * Báo lỗi đọc nội dung cho HttpClient.
     */
    @Override
    public void onError(Throwable error) {
      result.completeExceptionally(error);
    }

    /**
     * Hoàn tất bằng chuỗi UTF-8 của toàn bộ nội dung đã nhận.
     */
    @Override
    public void onComplete() {
      result.complete(bytes.toString(StandardCharsets.UTF_8));
    }
  }
}

package group3.application.recommendation;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.recommendation.RecommendationContext;
import group3.application.port.recommendation.RecommendationContext.Candidate;
import group3.application.port.recommendation.RecommendationContext.CatalogScope;
import group3.application.port.recommendation.RecommendationContext.ProductText;
import group3.application.port.recommendation.RecommendationException;
import group3.application.port.recommendation.RecommendationProvider;
import group3.application.port.recommendation.RecommendationResult;
import group3.application.profile.Shopper;
import group3.application.profile.ShopperContext;
import group3.domain.catalog.Product;
import group3.domain.order.Order;
import group3.domain.order.OrderItem;
import group3.domain.recommendation.RecommendationPlacement;
import group3.domain.recommendation.RecommendationRecord;
import group3.domain.tracking.BehaviorProfile;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.ValidationException;
import group3.shared.validation.Guard;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Điều phối một lượt gợi ý: lập ngữ cảnh từ catalog, giỏ và hồ sơ hành vi; gọi thành phần gợi ý ngoài giao
 * dịch; kiểm tra kết quả, dùng bộ luật dự phòng khi thành phần lỗi, chậm hoặc trả dữ liệu sai; cuối cùng ghi
 * bản ghi kiểm tra và chỉ trả sản phẩm còn đang bán.
 */
public final class RecommendationService {
  // Số ứng viên tối đa gửi cho thành phần gợi ý.
  private static final int MAX_CANDIDATES = 200;
  private static final Pattern HM_ARTICLE = Pattern.compile("[0-9]{10}");
  private static final String HM_CATEGORY = "hm-type-";
  // Số bản ghi kiểm tra tối đa giữ trong kho RAM.
  public static final int MAX_RECORDS = 1000;
  // Số lần lỗi liên tiếp để tạm ngừng gọi thành phần gợi ý.
  private static final int FAILURE_THRESHOLD = 3;
  // Thời gian tạm ngừng gọi thành phần sau chuỗi lỗi.
  private static final Duration OPEN_DURATION = Duration.ofSeconds(30);

  /**
   * Một sản phẩm được gợi ý kèm mã lý do.
   *
   * @param product Sản phẩm đang bán.
   * @param reasonCode Mã lý do gợi ý.
   */
  public record Recommendation(Product product, String reasonCode) {}

  /**
   * Kết quả trả cho tầng giao diện.
   *
   * @param requestId ID lượt gợi ý để client gửi kèm sự kiện hiển thị/nhấn.
   * @param placement Vị trí hiển thị.
   * @param componentVersion Phiên bản đã tạo kết quả.
   * @param fallbackReason Lý do dùng dự phòng, null nếu không dùng.
   * @param items Các sản phẩm theo thứ tự ưu tiên.
   */
  public record Recommendations(
      String requestId,
      RecommendationPlacement placement,
      String componentVersion,
      String fallbackReason,
      List<Recommendation> items) {
    /**
     * Kiểm tra lượt gợi ý có dùng phương án dự phòng.
     */
    public boolean isFallback() {
      return fallbackReason != null;
    }
  }

  /**
   * Ngữ cảnh đã lập cùng chủ sở hữu của lượt gợi ý.
   *
   * @param context Ngữ cảnh gửi cho thành phần gợi ý.
   * @param ownerKey Khóa chủ sở hữu, có thể null.
   */
  private record Prepared(RecommendationContext context, String ownerKey, Set<String> allowed) {}

  private record CatalogData(long revision, List<Candidate> byPopularity, Set<String> eligible, CatalogScope scope) {}

  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Repository lưu đơn hàng để thống kê sản phẩm mua chung.
  private final Repository<Order> orders;
  // Repository lưu hồ sơ hành vi.
  private final Repository<BehaviorProfile> behaviors;
  // Repository lưu bản ghi kiểm tra các lượt gợi ý.
  private final Repository<RecommendationRecord> records;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Xác định người mua của yêu cầu hiện tại nếu có.
  private final ShopperContext shoppers;
  // Thành phần gợi ý chính: bộ luật nội bộ hoặc dịch vụ Python.
  private final RecommendationProvider provider;
  // Bộ luật nội bộ dùng khi thành phần chính không dùng được.
  private final RecommendationProvider fallback = new RuleBasedRecommendationProvider();
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;
  private final RecommendationSignals signals;
  private volatile CatalogData cachedCatalog;
  // Số lần lỗi liên tiếp của thành phần chính.
  private int consecutiveFailures;
  // Thời điểm được gọi lại thành phần chính sau khi tạm ngừng, null nếu đang hoạt động.
  private Instant openUntil;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public RecommendationService(
      Repository<Product> products,
      Repository<Order> orders,
      Repository<BehaviorProfile> behaviors,
      Repository<RecommendationRecord> records,
      UnitOfWork tx,
      ShopperContext shoppers,
      RecommendationProvider provider,
      Clock clock) {
    this(products, orders, behaviors, records, tx, shoppers, provider, clock, null);
  }

  public RecommendationService(
      Repository<Product> products,
      Repository<Order> orders,
      Repository<BehaviorProfile> behaviors,
      Repository<RecommendationRecord> records,
      UnitOfWork tx,
      ShopperContext shoppers,
      RecommendationProvider provider,
      Clock clock,
      RecommendationSignals signals) {
    this.products = products;
    this.orders = orders;
    this.behaviors = behaviors;
    this.records = records;
    this.tx = tx;
    this.shoppers = shoppers;
    this.provider = Guard.notNull(provider, "Recommendation provider");
    this.clock = clock;
    this.signals = signals;
  }

  /**
   * Tạo gợi ý cho vị trí đã chọn; vị trí RELATED bắt buộc có sản phẩm gốc đang bán.
   */
  public Recommendations recommend(
      RecommendationPlacement placement, String anchorProductId, int limit) {
    return recommend(placement, anchorProductId, limit, null, null);
  }

  /** Homepage ranking uses one catalog representative per product code. */
  public Recommendations recommendForHome(
      RecommendationPlacement placement, int limit, Set<String> representativeIds) {
    if (placement != RecommendationPlacement.HOME && placement != RecommendationPlacement.PERSONALIZED)
      throw new ValidationException("INVALID_PLACEMENT");
    return recommend(placement, null, limit, Set.copyOf(representativeIds), null);
  }

  /** Rank one purchasable article per product family and exclude every color of the viewed product. */
  public Recommendations recommendForProduct(String anchorProductId, int limit, Map<String, String> productKeys) {
    return recommend(RecommendationPlacement.RELATED, anchorProductId, limit, null, Map.copyOf(productKeys));
  }

  private Recommendations recommend(RecommendationPlacement placement, String anchorProductId,
      int limit, Set<String> representativeIds, Map<String, String> productKeys) {
    Guard.notNull(placement, "Placement");
    if (limit < 1 || limit > 50) throw new ValidationException("INVALID_LIMIT");
    if (placement == RecommendationPlacement.RELATED) Guard.notBlank(anchorProductId, "Product");
    long started = System.nanoTime();
    Prepared prepared =
        tx.recommendationRead(
            () ->
                prepare(
                    placement,
                    placement == RecommendationPlacement.RELATED ? anchorProductId : null,
                    limit, representativeIds, productKeys));
    RecommendationContext context = prepared.context();
    Set<String> allowed = prepared.allowed();
    String fallbackReason = null;
    List<RecommendationResult.Item> chosen = List.of();
    String version = RuleBasedRecommendationProvider.VERSION;
    if (isOpen()) {
      fallbackReason = "CIRCUIT_OPEN";
    } else {
      try {
        RecommendationResult result = provider.recommend(context);
        if (result == null) throw new RecommendationException("INVALID_RESPONSE");
        chosen = filter(result.items(), allowed, limit);
        if (chosen.isEmpty() && !allowed.isEmpty())
          throw new RecommendationException("EMPTY_RESULT");
        version = result.componentVersion();
        fallbackReason = result.fallbackReason();
        succeeded();
      } catch (RecommendationException e) {
        fallbackReason = e.getReason();
        failed();
      } catch (RuntimeException e) {
        fallbackReason = "UNAVAILABLE";
        failed();
      }
    }
    if (chosen.isEmpty() && fallbackReason != null) {
      RecommendationResult rules = fallback.recommend(context);
      chosen = filter(rules.items(), allowed, limit);
      version = rules.componentVersion();
    }
    long latency = (System.nanoTime() - started) / 1_000_000;
    String reason = fallbackReason;
    String finalVersion = version;
    List<RecommendationResult.Item> ranked = chosen;
    return tx.recommendationWrite(() -> store(prepared, ranked, finalVersion, reason, latency));
  }

  /**
   * Lập ngữ cảnh: sản phẩm gốc, giỏ, sở thích, số lần mua chung và danh sách ứng viên còn hàng.
   */
  private Prepared prepare(RecommendationPlacement placement, String anchorId, int limit,
      Set<String> representativeIds, Map<String, String> productKeys) {
    Optional<Shopper> currentShopper = shoppers.optional();
    String owner = currentShopper.map(Shopper::ownerKey).orElse(null);
    // Hot Hits uses the model's cold-start popularity route and global sales/activity.
    boolean popularityOnly = placement == RecommendationPlacement.HOME && representativeIds != null;
    Optional<Shopper> shopper = popularityOnly ? Optional.empty() : currentShopper;
    Product anchor =
        anchorId == null
            ? null
            : products
                .findById(anchorId)
                .filter(Product::isOnSale)
                .orElseThrow(() -> new NotFoundException("RESOURCE_NOT_FOUND"));
    List<Product> cart =
        shopper
            .map(s -> s.cart().getItems().stream().map(i -> i.getVariant().getProduct()).distinct().toList())
            .orElse(List.of());
    BehaviorProfile behavior = popularityOnly || owner == null ? null : behaviors.findById(owner).orElse(null);
    Set<String> categories = new LinkedHashSet<>();
    Set<String> brands = new LinkedHashSet<>();
    if (placement == RecommendationPlacement.CART)
      for (Product p : cart) {
        categories.add(p.getCategory().getId());
        brands.add(p.getBrand().toLowerCase(Locale.ROOT));
      }
    if (behavior != null) {
      categories.addAll(behavior.topCategories(3));
      brands.addAll(behavior.topBrands(3));
    }
    Set<String> excluded = new LinkedHashSet<>();
    if (anchor != null) excluded.add(anchor.getId());
    if (placement == RecommendationPlacement.CART) cart.forEach(p -> excluded.add(p.getId()));
    String anchorCategory = anchor == null ? null : anchor.getCategory().getId();
    List<String> cartIds = cart.stream().map(Product::getId).toList();
    List<String> recentIds = behavior == null ? List.of() : behavior.getRecentProducts();
    CatalogData data = catalogData();
    if (productKeys != null) {
      // The catalog is already ordered by sales, so each family contributes its most popular in-stock article.
      Set<String> seenFamilies = new LinkedHashSet<>();
      seenFamilies.add(productKeys.get(anchorId));
      representativeIds = data.byPopularity().stream()
          .filter(candidate -> productKeys.containsKey(candidate.productId()))
          .filter(candidate -> seenFamilies.add(productKeys.get(candidate.productId())))
          .map(Candidate::productId).collect(java.util.stream.Collectors.toSet());
    }
    if (representativeIds != null) data = restrictCatalog(data, representativeIds);
    Set<String> selectedCategories = new LinkedHashSet<>(categories);
    if (anchorCategory != null) selectedCategories.add(anchorCategory);
    List<Candidate> candidates = java.util.stream.Stream.concat(
        data.byPopularity().stream().filter(p -> selectedCategories.contains(p.categoryId())),
        data.byPopularity().stream().filter(p -> !selectedCategories.contains(p.categoryId())))
        .filter(p -> !excluded.contains(p.productId())).limit(MAX_CANDIDATES).toList();
    RecommendationContext.Signals evidence = null;
    CatalogScope catalog = null;
    if (signals != null) {
      evidence = signals.collect(shopper, data.eligible(), clock.instant());
      catalog = data.scope();
    }
    RecommendationContext context =
        new RecommendationContext(
            UUID.randomUUID().toString(),
            placement,
            popularityOnly || owner == null ? null : Fingerprint.of("subject", owner),
            anchor == null ? null : candidate(anchor),
            cartIds,
            recentIds,
            List.copyOf(categories),
            List.copyOf(brands),
            anchor == null ? Map.of() : boughtTogether(anchor),
            candidates,
            limit,
            evidence,
            catalog);
    Set<String> allowed;
    if (catalog == null) allowed = Set.copyOf(candidates.stream().map(Candidate::productId).toList());
    else if (excluded.isEmpty()) allowed = data.eligible();
    else {
      allowed = new java.util.HashSet<>(data.eligible());
      allowed.removeAll(excluded);
    }
    return new Prepared(context, owner, allowed);
  }

  /**
   * Truyền toàn bộ ID đủ điều kiện. Sản phẩm H&M đã có vector trong artifact tạo từ cùng bản catalog.
   */
  private CatalogData catalogData() {
    long revision = tx.catalogRevision();
    CatalogData data = cachedCatalog;
    if (data != null && data.revision() == revision) return data;
    synchronized (this) {
      data = cachedCatalog;
      if (data != null && data.revision() == revision) return data;
      CatalogData fresh = createCatalog(revision, products.findAll(), data);
      if (data == null || revision > data.revision()) cachedCatalog = fresh;
      return fresh;
    }
  }

  private static CatalogData restrictCatalog(CatalogData data, Set<String> representativeIds) {
    List<String> ids = data.scope().eligibleProductIds().stream()
        .filter(representativeIds::contains).toList();
    if (ids.equals(data.scope().eligibleProductIds())) return data;
    Set<String> eligible = Set.copyOf(ids);
    String key = Fingerprint.of(data.scope().cacheKey(), Fingerprint.of(ids.toArray(String[]::new)));
    CatalogScope scope = new CatalogScope(ids, data.scope().metadata(), key);
    return new CatalogData(data.revision(), data.byPopularity().stream()
        .filter(candidate -> eligible.contains(candidate.productId())).toList(), eligible, scope);
  }

  private static CatalogData createCatalog(long revision, List<Product> allProducts, CatalogData previous) {
    List<Candidate> candidates = allProducts.stream().filter(p -> p.isOnSale() && p.getTotalStock() > 0)
        .sorted(Comparator.comparingInt(Product::getSoldCount).reversed().thenComparing(Product::getId))
        .map(RecommendationService::candidate).toList();
    List<String> ids = candidates.stream().map(Candidate::productId).sorted().toList();
    Map<String, ProductText> metadata = new HashMap<>();
    for (Product product : allProducts) {
      String id = product.getId();
      String category = product.getCategory().getId();
      String sourceType = category.startsWith(HM_CATEGORY) ? category.substring(HM_CATEGORY.length()) : "";
      if (!sourceType.isEmpty() && HM_ARTICLE.matcher(id).matches()) continue;
      metadata.put(id, new ProductText(product.getName(), Objects.toString(product.getDescription(), ""),
          product.getCategory().getName(), sourceType));
    }
    // Sales and price changes can change fallback candidates without changing model eligibility or text.
    if (previous != null && previous.scope().eligibleProductIds().equals(ids) && previous.scope().metadata().equals(metadata))
      return new CatalogData(revision,candidates,previous.eligible(),previous.scope());
    return new CatalogData(revision, candidates, Set.copyOf(ids), new CatalogScope(ids, metadata, UUID.randomUUID().toString()));
  }

  /**
   * Đếm số đơn đã giao và đã trả tiền có mua chung từng sản phẩm với sản phẩm gốc.
   */
  private Map<String, Integer> boughtTogether(Product anchor) {
    if (signals != null) {
      var indexed = signals.indexedBoughtTogether(anchor.getId());
      if (indexed != null) return indexed;
    }
    Map<String, Integer> counts = new HashMap<>();
    for (Order order : orders.findAll()) {
      if (!order.isSettledPurchase()) continue;
      Set<String> ids = new LinkedHashSet<>();
      for (OrderItem item : order.getItems()) ids.add(item.getVariant().getProduct().getId());
      if (ids.remove(anchor.getId())) ids.forEach(id -> counts.merge(id, 1, Integer::sum));
    }
    return counts;
  }

  /**
   * Chỉ giữ sản phẩm thuộc danh sách ứng viên, bỏ trùng, bỏ điểm không hữu hạn và cắt theo giới hạn.
   */
  private static List<RecommendationResult.Item> filter(
      List<RecommendationResult.Item> items, Set<String> allowed, int limit) {
    Set<String> seen = new LinkedHashSet<>();
    List<RecommendationResult.Item> result = new ArrayList<>();
    var ordered = items.stream()
        .filter(item -> item != null && item.productId() != null && Double.isFinite(item.score()))
        .sorted(Comparator.comparingDouble(RecommendationResult.Item::score).reversed())
        .toList();
    for (RecommendationResult.Item item : ordered) {
      if (result.size() >= limit) break;
      if (allowed.contains(item.productId()) && seen.add(item.productId())) result.add(item);
    }
    return result;
  }

  /**
   * Đọc lại sản phẩm trong giao dịch ghi, bỏ sản phẩm vừa ngừng bán hoặc hết hàng, rồi lưu bản ghi kiểm tra.
   */
  private Recommendations store(
      Prepared prepared,
      List<RecommendationResult.Item> ranked,
      String version,
      String fallbackReason,
      long latency) {
    RecommendationContext context = prepared.context();
    List<Recommendation> items = new ArrayList<>();
    for (RecommendationResult.Item item : ranked)
      products
          .findById(item.productId())
          .filter(p -> p.isOnSale() && p.getTotalStock() > 0)
          .ifPresent(p -> items.add(new Recommendation(tx.snapshot(p), reasonCode(item.reasonCode()))));
    records.insert(
        new RecommendationRecord(
            context.requestId(),
            context.placement(),
            prepared.ownerKey(),
            context.anchor() == null ? null : context.anchor().productId(),
            version,
            items.stream().map(r -> r.product().getId()).toList(),
            fallbackReason,
            latency,
            clock.instant()));
    if (!tx.durableRecommendationRecords()) {
      List<RecommendationRecord> all = records.findAll();
      if (all.size() > MAX_RECORDS)
        all.stream().sorted(Comparator.comparing(RecommendationRecord::getCreatedAt))
            .limit(all.size() - (long) MAX_RECORDS).forEach(records::delete);
    }
    return new Recommendations(
        context.requestId(), context.placement(), version, fallbackReason, List.copyOf(items));
  }

  /**
   * Chuyển sản phẩm sang dữ liệu ứng viên gửi cho thành phần gợi ý.
   */
  private static Candidate candidate(Product product) {
    return new Candidate(
        product.getId(),
        product.getCategory().getId(),
        product.getBrand(),
        product.getPrice().amount(),
        product.getSoldCount());
  }

  /**
   * Chỉ nhận mã lý do dạng chữ in hoa và gạch dưới; giá trị khác được thay bằng RECOMMENDED.
   */
  private static String reasonCode(String value) {
    return value != null && value.matches("[A-Z_]{1,40}") ? value : "RECOMMENDED";
  }

  /**
   * Kiểm tra thành phần chính có đang bị tạm ngừng gọi sau chuỗi lỗi.
   */
  private synchronized boolean isOpen() {
    if (openUntil == null) return false;
    if (clock.instant().isBefore(openUntil)) return true;
    openUntil = null;
    return false;
  }

  /**
   * Xóa bộ đếm lỗi sau một lần gọi thành công.
   */
  private synchronized void succeeded() {
    consecutiveFailures = 0;
  }

  /**
   * Tăng bộ đếm lỗi và tạm ngừng gọi thành phần chính khi đạt ngưỡng.
   */
  private synchronized void failed() {
    consecutiveFailures++;
    if (consecutiveFailures >= FAILURE_THRESHOLD) {
      openUntil = clock.instant().plus(OPEN_DURATION);
      consecutiveFailures = 0;
    }
  }
}

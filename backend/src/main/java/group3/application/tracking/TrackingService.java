package group3.application.tracking;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.profile.Shopper;
import group3.application.profile.ShopperContext;
import group3.domain.catalog.Product;
import group3.domain.order.Order;
import group3.domain.order.OrderItem;
import group3.domain.recommendation.RecommendationRecord;
import group3.domain.tracking.BehaviorProfile;
import group3.domain.tracking.EventType;
import group3.domain.tracking.InteractionEvent;
import group3.shared.exception.ConflictException;
import group3.shared.exception.ValidationException;
import group3.shared.validation.Guard;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Ghi nhận sự kiện hành vi từ client (hiển thị, nhấn, xem) và từ backend (yêu thích, giỏ hàng, mua hàng).
 * Chống ghi trùng theo event_id, kiểm tra sản phẩm và thời điểm, rồi cập nhật hồ sơ hành vi của chủ sở hữu.
 */
public final class TrackingService {
  // Số sự kiện tối đa trong một lần gửi lô.
  public static final int MAX_BATCH = 100;
  // Số sự kiện tối đa giữ trong kho RAM; sự kiện cũ nhất bị loại khi vượt ngưỡng.
  public static final int MAX_STORED_EVENTS = 5000;
  // Sự kiện cũ hơn khoảng này không còn được nhận.
  private static final Duration MAX_AGE = Duration.ofDays(7);
  // Độ lệch đồng hồ cho phép khi client gửi thời điểm trong tương lai.
  private static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);
  // Thời gian xem tối đa hợp lệ của một sự kiện VIEW.
  private static final long MAX_DWELL_MILLIS = Duration.ofHours(24).toMillis();

  /**
   * Dữ liệu một sự kiện client gửi lên.
   *
   * @param eventId UUID do client tạo để chống ghi trùng.
   * @param type Tên loại sự kiện.
   * @param productId ID sản phẩm liên quan.
   * @param recommendationRequestId ID lượt gợi ý đã hiển thị sản phẩm, có thể null.
   * @param occurredAt Thời điểm hành vi xảy ra.
   * @param dwellMillis Thời gian xem của sự kiện VIEW, có thể null.
   */
  public record EventCommand(
      String eventId,
      String type,
      String productId,
      String recommendationRequestId,
      Instant occurredAt,
      Long dwellMillis) {}

  /**
   * Kết quả xử lý một sự kiện.
   */
  public enum Status {
    ACCEPTED,
    DUPLICATE,
    REJECTED
  }

  /**
   * Kết quả của từng sự kiện, kèm mã lỗi khi bị từ chối.
   *
   * @param eventId ID sự kiện client gửi.
   * @param status Kết quả xử lý.
   * @param code Mã lỗi khi bị từ chối, null trong trường hợp khác.
   */
  public record EventResult(String eventId, Status status, String code) {}

  // Repository lưu sự kiện hành vi.
  private final Repository<InteractionEvent> events;
  // Repository lưu hồ sơ hành vi theo chủ sở hữu.
  private final Repository<BehaviorProfile> behaviors;
  // Repository lưu sản phẩm cùng các biến thể.
  private final Repository<Product> products;
  // Repository lưu bản ghi các lượt gợi ý.
  private final Repository<RecommendationRecord> recommendations;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Xác định người mua của yêu cầu hiện tại.
  private final ShopperContext shoppers;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;
  private final boolean retainHistory;

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public TrackingService(
      Repository<InteractionEvent> events,
      Repository<BehaviorProfile> behaviors,
      Repository<Product> products,
      Repository<RecommendationRecord> recommendations,
      UnitOfWork tx,
      ShopperContext shoppers,
      Clock clock) {
    this(events, behaviors, products, recommendations, tx, shoppers, clock, false);
  }

  public TrackingService(
      Repository<InteractionEvent> events,
      Repository<BehaviorProfile> behaviors,
      Repository<Product> products,
      Repository<RecommendationRecord> recommendations,
      UnitOfWork tx,
      ShopperContext shoppers,
      Clock clock,
      boolean retainHistory) {
    this.events = events;
    this.behaviors = behaviors;
    this.products = products;
    this.recommendations = recommendations;
    this.tx = tx;
    this.shoppers = shoppers;
    this.clock = clock;
    this.retainHistory = retainHistory;
  }

  /**
   * Ghi một sự kiện của người mua hiện tại; sự kiện không hợp lệ được báo lỗi thay vì trả kết quả.
   */
  public EventResult record(EventCommand command) {
    EventResult result = tx.durableRecommendationRecords()
        ? tx.recommendationWrite(() -> accept(shoppers.current().ownerKey(), command))
        : tx.write(() -> accept(shoppers.current().ownerKey(), command));
    if (result.status() == Status.REJECTED) {
      if ("EVENT_ID_CONFLICT".equals(result.code())) throw new ConflictException(result.code());
      throw new ValidationException(result.code());
    }
    return result;
  }

  /**
   * Ghi một lô tối đa 100 sự kiện trong cùng giao dịch; từng sự kiện được nhận hoặc từ chối độc lập.
   */
  public List<EventResult> recordBatch(List<EventCommand> commands) {
    Guard.notNull(commands, "Events");
    if (commands.isEmpty() || commands.size() > MAX_BATCH)
      throw new ValidationException("INVALID_BATCH_SIZE");
    java.util.function.Supplier<List<EventResult>> action = () -> {
          String owner = shoppers.current().ownerKey();
          return commands.stream().map(command -> accept(owner, command)).toList();
        };
    return tx.durableRecommendationRecords() ? tx.recommendationWrite(action) : tx.write(action);
  }

  /** Complete a storefront view already counted at page entry, without recording another interaction. */
  public void completeView(String eventId, long dwellMillis) {
    if (dwellMillis < 0 || dwellMillis > MAX_DWELL_MILLIS)
      throw new ValidationException("INVALID_DWELL_TIME");
    java.util.function.Supplier<Void> action = () -> {
      String owner = shoppers.current().ownerKey();
      events.findById(eventId)
          .filter(event -> event.getType() == EventType.VIEW && event.getDwellMillis() == null)
          .filter(event -> shoppers.ownsProfileData(owner, event.getOwnerKey()))
          .ifPresent(event -> events.save(event.withDwellMillis(dwellMillis)));
      return null;
    };
    if (tx.durableRecommendationRecords()) tx.recommendationWrite(action);
    else tx.write(action);
  }

  /**
   * Ghi sự kiện do backend tạo trong giao dịch của nghiệp vụ gọi tới; bỏ qua nếu ID đã được ghi.
   */
  public void recordBackendEvent(String ownerKey, EventType type, Product product, String eventId) {
    tx.run(
        () -> {
          if (events.findById(eventId).isPresent()) return;
          Instant now = clock.instant();
          events.insert(
              new InteractionEvent(
                  eventId, ownerKey, type, product.getId(), null, null, now, now, true));
          updateBehavior(ownerKey, type, product, now);
          prune();
        });
  }

  /**
   * Ghi sự kiện mua hàng cho từng dòng của đơn vừa xác nhận; ID được suy ra từ đơn và SKU nên gọi lại không
   * tạo bản ghi mới.
   */
  public void recordPurchase(Order order) {
    String owner = Shopper.userKey(order.getCustomer().getId());
    for (OrderItem item : order.getItems()) {
      String seed = "purchase:" + order.getId() + ":" + item.getVariant().getId();
      String id = UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
      recordBackendEvent(owner, EventType.PURCHASE, item.getVariant().getProduct(), id);
    }
  }

  /**
   * Kiểm tra, chống trùng rồi lưu sự kiện client cùng cập nhật hồ sơ hành vi.
   */
  private EventResult accept(String owner, EventCommand command) {
    if (command == null) return new EventResult(null, Status.REJECTED, "INVALID_EVENT");
    if (!isUuid(command.eventId()))
      return new EventResult(command.eventId(), Status.REJECTED, "INVALID_EVENT_ID");
    String eventId = command.eventId().toLowerCase(Locale.ROOT);
    EventType type = parseType(command.type());
    if (type == null) return new EventResult(eventId, Status.REJECTED, "INVALID_EVENT_TYPE");
    if (!type.isClientAllowed())
      return new EventResult(eventId, Status.REJECTED, "EVENT_TYPE_NOT_ALLOWED");
    if (command.occurredAt() == null)
      return new EventResult(eventId, Status.REJECTED, "INVALID_TIMESTAMP");
    String fingerprint =
        InteractionEvent.fingerprintOf(
            owner,
            type,
            command.productId(),
            command.recommendationRequestId(),
            command.dwellMillis(),
            command.occurredAt());
    Optional<InteractionEvent> existing = events.findById(eventId);
    if (existing.isPresent())
      return existing.get().getFingerprint().equals(fingerprint)
          ? new EventResult(eventId, Status.DUPLICATE, null)
          : new EventResult(eventId, Status.REJECTED, "EVENT_ID_CONFLICT");
    String error = validate(owner, command, type);
    if (error != null) return new EventResult(eventId, Status.REJECTED, error);
    Product product = products.getById(command.productId());
    Instant now = clock.instant();
    try {
      events.insert(new InteractionEvent(
            eventId,
            owner,
            type,
            product.getId(),
            command.recommendationRequestId(),
            command.dwellMillis(),
            command.occurredAt(),
            now,
            false));
    } catch (ConflictException duplicate) {
      // Independent SQL impression writers can race on the same event_id.
      var committed = events.findById(eventId).orElseThrow(() -> duplicate);
      return committed.getFingerprint().equals(fingerprint)
          ? new EventResult(eventId, Status.DUPLICATE, null)
          : new EventResult(eventId, Status.REJECTED, "EVENT_ID_CONFLICT");
    }
    updateBehavior(owner, type, product, now);
    prune();
    return new EventResult(eventId, Status.ACCEPTED, null);
  }

  /**
   * Trả mã lỗi đầu tiên tìm thấy hoặc null nếu sự kiện hợp lệ.
   */
  private String validate(String owner, EventCommand command, EventType type) {
    if (command.productId() == null
        || products.findById(command.productId()).filter(Product::isOnSale).isEmpty())
      return "UNKNOWN_PRODUCT";
    Instant now = clock.instant();
    if (command.occurredAt().isAfter(now.plus(MAX_CLOCK_SKEW))
        || command.occurredAt().isBefore(now.minus(MAX_AGE))) return "INVALID_TIMESTAMP";
    Long dwell = command.dwellMillis();
    if (dwell != null && (type != EventType.VIEW || dwell < 0 || dwell > MAX_DWELL_MILLIS))
      return "INVALID_DWELL_TIME";
    String recommendation = command.recommendationRequestId();
    if (recommendation != null
        && recommendations
            .findById(recommendation)
            .filter(r -> shoppers.ownsProfileData(owner, r.getOwnerKey()))
            .filter(r -> r.contains(command.productId()))
            .isEmpty()) return "UNKNOWN_RECOMMENDATION";
    return null;
  }

  /**
   * Cộng sự kiện vào hồ sơ hành vi, tạo hồ sơ nếu chủ sở hữu chưa có.
   */
  private void updateBehavior(String owner, EventType type, Product product, Instant at) {
    Optional<BehaviorProfile> existing = behaviors.findById(owner);
    BehaviorProfile profile = existing.orElseGet(() -> new BehaviorProfile(owner));
    profile.record(type, product, at);
    if (existing.isPresent()) behaviors.save(profile);
    else behaviors.insert(profile);
  }

  /**
   * Loại các sự kiện cũ nhất khi kho RAM vượt ngưỡng để giao dịch không chậm dần theo thời gian.
   */
  private void prune() {
    if (retainHistory) return;
    List<InteractionEvent> all = events.findAll();
    if (all.size() <= MAX_STORED_EVENTS) return;
    all.stream()
        .sorted(Comparator.comparing(InteractionEvent::getReceivedAt))
        .limit(all.size() - (long) MAX_STORED_EVENTS)
        .forEach(events::delete);
  }

  /**
   * Chấp nhận UUID ở dạng chuẩn 36 ký tự.
   */
  private static boolean isUuid(String value) {
    if (value == null || value.length() != 36) return false;
    try {
      return UUID.fromString(value).toString().equalsIgnoreCase(value);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  /**
   * Đổi tên loại sự kiện sang enum, trả null nếu không hợp lệ.
   */
  private static EventType parseType(String value) {
    if (value == null) return null;
    try {
      return EventType.valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}

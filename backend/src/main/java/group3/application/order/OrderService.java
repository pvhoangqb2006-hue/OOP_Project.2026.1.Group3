package group3.application.order;

import group3.application.idempotency.IdempotencyService;
import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.shipping.ShippingProvider;
import group3.application.security.AccessPolicy;
import group3.application.tracking.TrackingService;
import group3.domain.account.Address;
import group3.domain.account.Customer;
import group3.domain.cart.PriceQuote;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.order.PaymentStatus;
import group3.domain.order.Shipment;
import group3.domain.promotion.Voucher;
import group3.shared.crypto.Fingerprint;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.PaymentDeclinedException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;

/**
 * Điều phối đặt hàng, thanh toán, hủy và giao hàng. Ghi trạng thái trong giao dịch, gọi nhà cung cấp bên
 * ngoài rồi ghi nhận kết quả để kiểm soát thao tác đồng thời.
 */
public final class OrderService {
  private static final String CHECKOUT_OPERATION = "order.create";
  // Repository lưu đơn hàng.
  private final Repository<Order> orders;
  // Repository lưu mã giảm giá.
  private final Repository<Voucher> vouchers;
  // Repository lưu báo giá giỏ hàng.
  private final Repository<PriceQuote> quotes;
  // Ranh giới giao dịch đọc/ghi cho các thao tác dữ liệu.
  private final UnitOfWork tx;
  // Chính sách xác thực và kiểm tra quyền người thao tác.
  private final AccessPolicy access;
  // Dịch vụ chống thực thi yêu cầu trùng.
  private final IdempotencyService idempotency;
  // Cổng thu tiền và hoàn tiền.
  private final PaymentGateway gateway;
  // Nhà cung cấp tạo vận đơn.
  private final ShippingProvider shipping;
  // Dịch vụ ghi sự kiện mua hàng khi đơn được xác nhận.
  private final TrackingService tracking;
  // Nguồn thời gian được truyền vào để kiểm soát hạn và hỗ trợ kiểm thử.
  private final Clock clock;

  /**
   * Một trang đơn hàng theo thứ tự mới nhất cùng con trỏ trang tiếp theo.
   *
   * @param items Các đơn của trang.
   * @param nextCursor Con trỏ trang tiếp theo, null nếu đã hết.
   */
  public record OrderPage(List<Order> items, String nextCursor) {}

  /**
   * Nhận và lưu các thành phần phụ thuộc qua constructor để sử dụng trong các phương thức của lớp.
   */
  public OrderService(
      Repository<Order> orders,
      Repository<Voucher> vouchers,
      Repository<PriceQuote> quotes,
      UnitOfWork tx,
      AccessPolicy access,
      IdempotencyService idempotency,
      PaymentGateway gateway,
      ShippingProvider shipping,
      TrackingService tracking,
      Clock clock) {
    this.orders = orders;
    this.vouchers = vouchers;
    this.quotes = quotes;
    this.tx = tx;
    this.access = access;
    this.idempotency = idempotency;
    this.gateway = gateway;
    this.shipping = shipping;
    this.tracking = tracking;
    this.clock = clock;
  }

  /**
   * Chốt báo giá, giữ hàng và ghi biên nhận trong cùng giao dịch trước khi gọi cổng thanh toán.
   */
  public Order placeOrder(
      String quoteToken,
      long revision,
      Address address,
      PaymentMethod method,
      String voucherCode,
      String key) {
    Guard.notBlank(quoteToken, "Quote token");
    Guard.notNull(address, "Address");
    Guard.notNull(method, "Payment method");
    if (revision < 0) throw new group3.shared.exception.ValidationException("INVALID_REVISION");
    String fingerprint =
        Fingerprint.of(
            quoteToken,
            "" + revision,
            address.receiverName(),
            address.phone(),
            address.street(),
            address.city(),
            method.name(),
            voucherCode);
    IdempotencyService.Outcome<Order> result =
        tx.write(
            () -> {
              Customer customer = access.customer();
              return idempotency.executeOutcome(
                  customer.getId(),
                  CHECKOUT_OPERATION,
                  key,
                  fingerprint,
                  () -> {
                    PriceQuote quote = quotes.getById(quoteToken);
                    quote.verify(customer, revision, clock.instant());
                    requireNoOtherPayment(customer, null);
                    Voucher voucher =
                        voucherCode == null || voucherCode.isBlank()
                            ? null
                            : findVoucher(voucherCode);
                    Order order =
                        Order.prepare(
                            customer,
                            address,
                            method,
                            voucher,
                            clock.instant(),
                            quote.getExpiresAt(),
                            method.isOnline()
                                ? idempotency.receiptId(customer.getId(), CHECKOUT_OPERATION, key)
                                : null);
                    if (method.isOnline()) {
                      order.beginPayment(clock.instant());
                    } else {
                      order.reserve(clock.instant());
                      order.confirm();
                      tracking.recordPurchase(order);
                    }
                    orders.insert(order);
                    return order;
                  });
            });
    // Yêu cầu trùng nhận kết quả đã lưu; thanh toán còn dang dở trả xung đột để tránh thu lặp.
    if (result.replay()) {
      if (method.isOnline()
          && (result.value().getPayment().getStatus() == PaymentStatus.UNPAID
              || result.value().getPayment().getStatus() == PaymentStatus.PROCESSING))
        throw new ConflictException("OPERATION_IN_PROGRESS");
      return result.value();
    }
    if (method.isOnline()) {
      return charge(paymentCommand(result.value()));
    }
    return result.value();
  }

  /**
   * Dữ liệu đã chốt để gọi cổng thanh toán ngoài giao dịch lưu trữ.
   *
   * @param orderId ID đơn hàng.
   * @param amount Số tiền thập phân chính xác.
   * @param method Phương thức thanh toán.
   * @param key Khóa chống thu tiền trùng.
   */
  private record PaymentCommand(String orderId, Money amount, PaymentMethod method, String key) {}

  /**
   * Ghi trạng thái đang trả và giữ hàng, thu tiền ngoài giao dịch, sau đó xác nhận hoặc giải phóng hàng khi
   * bị từ chối chắc chắn.
   */
  public boolean processPayment(String id) {
    PaymentCommand command =
        tx.write(
            () -> {
              Customer customer = access.customer();
              Order order = own(id, customer);
              if (order.getPayment().isPaid()) return null;
              if (!order.getPayment().getMethod().isOnline())
                throw new BusinessRuleException("ONLINE_PAYMENT_REQUIRED");
              requireNoOtherPayment(customer, id);
              order.beginPayment(clock.instant());
              orders.save(order);
              return paymentCommand(order);
            });
    return command == null || charge(command).getPayment().isPaid();
  }

  private static PaymentCommand paymentCommand(Order order) {
    return new PaymentCommand(
        order.getId(), order.getTotal(), order.getPayment().getMethod(), order.paymentKey());
  }

  private Order charge(PaymentCommand command) {
    String transactionId;
    try {
      // Gọi nhà cung cấp sau khi giao dịch giữ hàng đã commit để không giữ khóa trong lúc chờ mạng.
      transactionId = gateway.charge(command.amount(), command.method(), command.key());
    } catch (PaymentDeclinedException decline) {
      return tx.write(() -> finishCharge(command, null, false));
    }
    // Kết quả chưa xác định giữ PROCESSING; không tự trả hàng hay thu lại với khóa mới.
    // Chỉ khi có mã giao dịch thành công mới xác nhận đơn trong giao dịch tiếp theo.
    return tx.write(() -> finishCharge(command, transactionId, true));
  }

  private Order finishCharge(PaymentCommand command, String transactionId, boolean paid) {
    Order order = orders.getById(command.orderId());
    if (order.getPayment().getStatus() == PaymentStatus.PROCESSING
        && order.paymentKey().equals(command.key())) {
      applyChargeResult(order, transactionId, paid);
    }
    return order;
  }

  void applyChargeResult(Order order, String transactionId, boolean paid) {
    if (paid) {
      order.getPayment().markPaid(transactionId);
      order.confirm();
      tracking.recordPurchase(order);
    } else {
      order.paymentFailed();
    }
    orders.save(order);
    if (order.getPayment().getAttempt() == 1 && order.getCheckoutReceiptId() != null) {
      idempotency.complete(order.getCheckoutReceiptId(), order);
    }
  }

  private void requireNoOtherPayment(Customer customer, String orderId) {
    if (orders.findAll().stream()
        .anyMatch(order -> !order.getId().equals(orderId)
            && order.belongsTo(customer) && order.getPayment().getStatus() == PaymentStatus.PROCESSING)) {
      throw new ConflictException("OPERATION_IN_PROGRESS");
    }
  }

  /**
   * Lấy các đơn của khách hàng hiện tại theo thứ tự mới nhất.
   */
  public List<Order> viewOrders() {
    return tx.read(
        () -> {
          Customer customer = access.customer();
          return orders.findAll().stream()
              .filter(o -> o.belongsTo(customer))
              .sorted(newestFirst())
              .toList();
        });
  }

  /**
   * Lấy một trang đơn của khách hàng hiện tại, mới nhất trước; con trỏ gắn với kích thước trang.
   */
  public OrderPage viewOrders(String cursor, int limit) {
    return tx.read(
        () -> {
          Customer customer = access.customer();
          return page(
              orders.findAll().stream().filter(o -> o.belongsTo(customer)).toList(),
              cursor,
              limit,
              "customer:" + customer.getId());
        });
  }

  /**
   * Cho nhân viên xem một trang đơn hàng, có thể lọc theo trạng thái; con trỏ gắn với bộ lọc đã dùng.
   */
  public OrderPage viewAllOrders(String cursor, int limit, OrderStatus status) {
    return tx.read(
        () -> {
          access.staff();
          return page(
              orders.findAll().stream()
                  .filter(o -> status == null || o.getStatus() == status)
                  .toList(),
              cursor,
              limit,
              "staff:" + status);
        });
  }

  /**
   * Lấy chi tiết sau khi kiểm tra chủ sở hữu đơn.
   */
  public Order viewOrderDetails(String id) {
    return tx.read(() -> own(id));
  }

  /**
   * Cho nhân viên xem mọi đơn theo thứ tự mới nhất.
   */
  public List<Order> viewAllOrders() {
    return tx.read(
        () -> {
          access.staff();
          return orders.findAll().stream().sorted(newestFirst()).toList();
        });
  }

  /**
   * Hủy đơn thuộc khách hàng hiện tại; hoàn khoản đã trả trước khi chốt hủy và trả hàng về kho.
   */
  public void cancelOrder(String id) {
    /**
     * Mã giao dịch và số tiền cần hoàn trước khi hủy đơn.
     *
     * @param transaction Mã giao dịch gốc cần hoàn.
     * @param amount Số tiền thập phân chính xác.
     */
    record Reversal(String transaction, Money amount) {}
    Reversal reversal =
        tx.write(
            () -> {
              Order order = own(id);
              if (order.getStatus() == OrderStatus.CANCELLED) return null;
              if (!order.canCancel()) throw new ConflictException("INVALID_ORDER_STATE");
              if (order.getPayment().isPaid()) {
                order.beginReversal(clock.instant());
                orders.save(order);
                return new Reversal(order.getPayment().getTransactionId(), order.getTotal());
              }
              order.cancel();
              orders.save(order);
              return null;
            });
    if (reversal == null) return;
    try {
      // Khóa gắn với ID đơn giúp nhà cung cấp nhận diện các lần hoàn tiền hủy bị gửi lại.
      gateway.refund(reversal.transaction(), reversal.amount(), "cancel:" + id);
    } catch (PaymentDeclinedException e) {
      tx.run(
          () -> {
            Order o = orders.getById(id);
            o.reversalFailed();
            orders.save(o);
          });
      throw e;
    }
    tx.run(
        () -> {
          Order order = orders.getById(id);
          order.getPayment().markRefunded();
          order.cancel();
          orders.save(order);
        });
  }

  /**
   * Cho nhân viên xác nhận đã giao; các thay đổi khác phải dùng hành động chuyên biệt.
   */
  public void updateOrderStatus(String id, OrderStatus status) {
    tx.run(
        () -> {
          access.staff();
          Order order = orders.getById(id);
          switch (status) {
            case DELIVERED -> order.deliver();
            default -> throw new BusinessRuleException("USE_DEDICATED_ORDER_ACTION");
          }
          orders.save(order);
        });
  }

  /**
   * Đánh dấu đang tạo vận đơn, gọi nhà vận chuyển ngoài giao dịch rồi gắn vận đơn; bỏ cờ nếu tạo thất bại.
   */
  public Shipment createShipment(String id) {
    Order snapshot =
        tx.write(
            () -> {
              access.staff();
              Order order = orders.getById(id);
              order.beginShipping();
              orders.save(order);
              return order;
            });
    Shipment shipment;
    try {
      shipment = shipping.createShipment(snapshot);
    } catch (RuntimeException e) {
      tx.run(() -> orders.getById(id).shippingFailed());
      throw e;
    }
    tx.run(
        () -> {
          Order order = orders.getById(id);
          order.ship(shipment);
          orders.save(order);
        });
    return shipment;
  }

  /**
   * Lấy đơn của khách hàng hiện tại; trả lỗi không tìm thấy nếu đơn thuộc người khác.
   */
  private Order own(String id) {
    return own(id, access.customer());
  }

  private Order own(String id, Customer customer) {
    Order order = orders.getById(id);
    if (!order.belongsTo(customer)) throw new NotFoundException("RESOURCE_NOT_FOUND");
    return order;
  }

  /**
   * Tìm mã voucher không phân biệt hoa/thường sau khi kiểm tra không rỗng.
   */
  private Voucher findVoucher(String code) {
    return vouchers.findAll().stream()
        .filter(v -> v.getCode().equalsIgnoreCase(Guard.notBlank(code, "Voucher")))
        .findFirst()
        .orElseThrow(() -> new NotFoundException("VOUCHER_NOT_FOUND"));
  }

  /**
   * Phân trang theo vị trí của đơn cuối trang trước (thời điểm tạo, ID) nên đơn mới phát sinh không làm lặp
   * hoặc bỏ sót đơn ở các trang sau.
   */
  private OrderPage page(List<Order> source, String cursor, int limit, String scope) {
    if (limit < 1 || limit > 50) throw new group3.shared.exception.ValidationException("INVALID_LIMIT");
    String filter = Fingerprint.of(scope, "" + limit);
    OrderCursor.Position after = cursor == null ? null : OrderCursor.decode(cursor, filter);
    List<Order> sorted =
        source.stream().filter(o -> after == null || after.precedes(o)).sorted(newestFirst()).toList();
    List<Order> selected = sorted.stream().limit(limit).toList();
    String next =
        sorted.size() > limit ? OrderCursor.encode(filter, selected.getLast()) : null;
    return new OrderPage(selected, next);
  }

  /**
   * Sắp đơn mới nhất trước, dùng ID để ổn định thứ tự nếu trùng thời điểm.
   */
  private static Comparator<Order> newestFirst() {
    return Comparator.comparing(Order::getCreatedAt).reversed().thenComparing(Order::getId);
  }
}

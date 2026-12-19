package group3.domain.order;

import group3.domain.account.Address;
import group3.domain.account.Customer;
import group3.domain.common.BaseEntity;
import group3.domain.promotion.Voucher;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Gốc tổng hợp đơn hàng, quản lý giữ hàng, thanh toán và chuyển trạng thái. Các dòng đơn giữ tên và đơn giá
 * lúc tạo để lịch sử không phụ thuộc giá mới.
 */
public final class Order extends BaseEntity {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Phí giao 30.000 VND; miễn phí khi tiền hàng đạt 500.000 VND.
  public static final Money SHIPPING_FEE = Money.of(30000), FREE_SHIPPING_FROM = Money.of(500000);
  // Khách hàng sở hữu đơn.
  private final Customer customer;
  // Các dòng hàng thuộc đối tượng.
  private final ArrayList<OrderItem> items;
  // Địa chỉ giao hàng đã chọn.
  private final Address shippingAddress;
  // Voucher áp dụng cho đơn, có thể null.
  private final Voucher voucher;
  // Tiền hàng, mức giảm và phí giao được chốt khi tạo đơn.
  private final Money subtotal, discount, shippingFee;
  // Thông tin và trạng thái thanh toán.
  private final Payment payment;
  // Thời điểm tạo đối tượng.
  private final Instant createdAt;
  // Phiên bản giỏ tại thời điểm chụp dữ liệu.
  private final long cartRevision;
  // Hạn báo giá dùng để kiểm tra trước khi giữ hàng.
  private final Instant quoteExpiresAt;
  // ID biên nhận tạo đơn cần hoàn tất khi lần thanh toán đầu tiên có kết quả.
  private final String checkoutReceiptId;
  // Trạng thái hiện tại của đối tượng.
  private OrderStatus status = OrderStatus.PENDING;
  // Vận đơn sau khi tạo thành công.
  private Shipment shipment;
  // Theo dõi giữ hàng, ghi số đã bán và các thao tác hoàn/hủy hoặc giao hàng đang diễn ra.
  private boolean reserved, saleRecorded, reversalInProgress, shippingInProgress;
  // Thời điểm bắt đầu lần thu/hoàn tiền gần nhất; bộ đối soát chỉ xử lý khi đã quá thời gian chờ.
  private Instant pendingSince;

  /**
   * Chụp các dòng từ giỏ không rỗng, tính tiền hàng, giảm giá và phí giao để tạo khoản thanh toán.
   */
  private Order(
      Customer customer,
      Address address,
      PaymentMethod method,
      Voucher voucher,
      Instant now,
      Instant quoteExpiresAt,
      String checkoutReceiptId) {
    this.customer = customer;
    this.shippingAddress = Guard.notNull(address, "Address");
    this.voucher = voucher;
    this.createdAt = now;
    this.quoteExpiresAt = quoteExpiresAt;
    this.checkoutReceiptId = checkoutReceiptId;
    this.cartRevision = customer.getCart().getRevision();
    this.items =
        new ArrayList<>(customer.getCart().getItems().stream()
            .map(i -> new OrderItem(i.getVariant(), i.getQuantity()))
            .toList());
    if (items.isEmpty()) throw new BusinessRuleException("EMPTY_CART");
    Money total = Money.ZERO;
    for (OrderItem item : items) total = total.plus(item.getSubtotal());
    this.subtotal = total;
    this.discount =
        voucher == null
            ? Money.ZERO
            : voucher.calculateDiscount(subtotal, now.atZone(ZoneOffset.UTC).toLocalDate());
    // Ngưỡng miễn phí giao hàng tính trên tiền hàng trước giảm giá.
    this.shippingFee = subtotal.isLessThan(FREE_SHIPPING_FROM) ? SHIPPING_FEE : Money.ZERO;
    this.payment = new Payment(method, subtotal.minus(discount).plus(shippingFee));
  }

  /**
   * Kiểm tra khách hàng đang hoạt động và phương thức hợp lệ rồi tạo đơn từ giỏ hiện tại.
   */
  public static Order prepare(
      Customer customer,
      Address address,
      PaymentMethod method,
      Voucher voucher,
      Instant now,
      Instant quoteExpiresAt,
      String checkoutReceiptId) {
    Guard.notNull(customer, "Customer").ensureActive();
    return new Order(
        customer, address, Guard.notNull(method, "Method"), voucher, now, quoteExpiresAt,
        checkoutReceiptId);
  }

  public String getCheckoutReceiptId() {
    return checkoutReceiptId;
  }

  /**
   * Kiểm tra báo giá, revision, giá, tồn kho và voucher trước khi giữ hàng và trừ lượt voucher.
   */
  public void reserve(Instant now) {
    if (reserved) throw new ConflictException("ALREADY_RESERVED");
    if (!now.isBefore(quoteExpiresAt)) throw new ConflictException("QUOTE_EXPIRED");
    if (customer.getCart().getRevision() != cartRevision)
      throw new ConflictException("CART_REVISION_MISMATCH");
    for (OrderItem item : items) {
      if (!item.getUnitPrice().equals(item.getVariant().getProduct().getPrice()))
        throw new ConflictException("PRICE_CHANGED");
      item.getVariant().checkCanSell(item.getQuantity());
    }
    if (voucher != null
        && !discount.equals(
            voucher.calculateDiscount(subtotal, now.atZone(ZoneOffset.UTC).toLocalDate())))
      throw new ConflictException("VOUCHER_CHANGED");
    // Chỉ trừ kho và lượt voucher sau khi toàn bộ điều kiện phía trên đã hợp lệ.
    for (OrderItem item : items) item.getVariant().decreaseStock(item.getQuantity());
    if (voucher != null) voucher.use();
    reserved = true;
  }

  /**
   * Chỉ bắt đầu thanh toán khi đơn chờ trả tiền và chưa hoàn/hủy; chuyển trạng thái trả tiền rồi giữ hàng.
   */
  public void beginPayment(Instant now) {
    if (status != OrderStatus.PENDING || reversalInProgress)
      throw new ConflictException("INVALID_ORDER_STATE");
    payment.begin();
    reserve(now);
    pendingSince = now;
  }

  /**
   * Ghi nhận từ chối thanh toán và giải phóng hàng cùng lượt voucher đã giữ.
   */
  public void paymentFailed() {
    payment.markFailed();
    releaseReservation(false);
  }

  /**
   * Xác nhận đơn đã giữ hàng và đáp ứng điều kiện trả tiền; ghi số đã bán, lưu địa chỉ và trừ hàng đã mua
   * khỏi giỏ.
   */
  public void confirm() {
    if (!reserved || payment.getMethod().isOnline() && !payment.isPaid())
      throw new BusinessRuleException("PAYMENT_REQUIRED");
    changeStatus(OrderStatus.CONFIRMED);
    for (OrderItem item : items) item.getVariant().getProduct().recordSale(item.getQuantity());
    saleRecorded = true;
    customer.addAddress(shippingAddress);
    customer.getCart().completePurchase(items);
  }

  /**
   * Đánh dấu bắt đầu tạo vận đơn cho đơn đã xác nhận, ngăn giao hàng hoặc hoàn tiền đồng thời.
   */
  public void beginShipping() {
    if (status != OrderStatus.CONFIRMED || shippingInProgress || reversalInProgress)
      throw new ConflictException("INVALID_ORDER_STATE");
    shippingInProgress = true;
  }

  /**
   * Bỏ cờ đang tạo vận đơn để cho phép thử lại sau lỗi vận chuyển.
   */
  public void shippingFailed() {
    shippingInProgress = false;
  }

  /**
   * Gắn vận đơn và chuyển sang đang giao khi thao tác tạo vận đơn hợp lệ.
   */
  public void ship(Shipment shipment) {
    if (!shippingInProgress || reversalInProgress)
      throw new ConflictException("INVALID_ORDER_STATE");
    Guard.notNull(shipment, "Shipment");
    changeStatus(OrderStatus.SHIPPING);
    this.shipment = shipment;
    shippingInProgress = false;
  }

  /**
   * Chuyển đơn sang đã giao; với COD, đồng thời ghi nhận đã thu tiền.
   */
  public void deliver() {
    changeStatus(OrderStatus.DELIVERED);
    if (!payment.getMethod().isOnline()) payment.markPaid("COD-" + getId());
  }

  /**
   * Kiểm tra không có thao tác cạnh tranh, bắt đầu hoàn tiền, khóa luồng hoàn/hủy và ghi thời điểm bắt đầu.
   */
  public void beginReversal(Instant now) {
    Guard.notNull(now, "Thời điểm");
    if (reversalInProgress || shippingInProgress || payment.getStatus() == PaymentStatus.PROCESSING)
      throw new ConflictException("OPERATION_IN_PROGRESS");
    if (!canCancel() && status != OrderStatus.DELIVERED)
      throw new ConflictException("INVALID_ORDER_STATE");
    payment.beginRefund();
    reversalInProgress = true;
    pendingSince = now;
  }

  /**
   * Khôi phục thanh toán về đã trả và bỏ cờ hoàn/hủy khi nhà cung cấp từ chối chắc chắn.
   */
  public void reversalFailed() {
    payment.refundFailed();
    reversalInProgress = false;
  }

  /**
   * Chuyển đơn sang đã hủy khi không còn thanh toán/hoàn tiền dang dở; trả hàng và lượt voucher.
   */
  public void cancel() {
    if (shippingInProgress
        || payment.getStatus() == PaymentStatus.PROCESSING
        || payment.isPaid()
        || payment.getStatus() == PaymentStatus.REFUNDING)
      throw new ConflictException("REVERSAL_REQUIRED");
    changeStatus(OrderStatus.CANCELLED);
    releaseReservation(true);
    reversalInProgress = false;
  }

  /**
   * Chỉ hoàn tất đơn hoàn tiền sau khi Payment đã REFUNDED, rồi trả hàng về kho.
   */
  public void refund() {
    if (payment.getStatus() != PaymentStatus.REFUNDED)
      throw new BusinessRuleException("REFUND_REQUIRED");
    changeStatus(OrderStatus.REFUNDED);
    releaseReservation(false);
    reversalInProgress = false;
  }

  /**
   * Trả tồn kho đã giữ và điều chỉnh số đã bán; hoàn lượt voucher khi chưa ghi bán hoặc khi hủy yêu cầu hoàn
   * lại lượt.
   */
  private void releaseReservation(boolean returnVoucher) {
    if (reserved) {
      for (OrderItem item : items) {
        item.getVariant().increaseStock(item.getQuantity());
        if (saleRecorded) item.getVariant().getProduct().recordReturn(item.getQuantity());
      }
      // Thất bại trước xác nhận hoặc hủy đơn trả lượt; hoàn tiền sau bán không tự trả lượt.
      if (voucher != null && (!saleRecorded || returnVoucher)) voucher.giveBack();
      reserved = false;
      saleRecorded = false;
    }
  }

  /**
   * Kiểm tra trạng thái hiện tại có cho phép chuyển sang đã hủy hay không.
   */
  public boolean canCancel() {
    return status.canChangeTo(OrderStatus.CANCELLED);
  }

  /**
   * Kiểm tra khách hàng truyền vào có phải chủ đơn hàng.
   */
  public boolean belongsTo(Customer user) {
    return customer.equals(user);
  }

  /**
   * Chỉ gán trạng thái mới nếu được phép bởi quy tắc OrderStatus.
   */
  private void changeStatus(OrderStatus next) {
    if (!status.canChangeTo(next)) throw new ConflictException("INVALID_ORDER_STATE");
    status = next;
  }

  /**
   * Trả số tiền phải thanh toán sau giảm giá và phí giao hàng.
   */
  public Money getTotal() {
    return payment.getAmount();
  }

  /**
   * Trả khách hàng sở hữu đơn.
   */
  public Customer getCustomer() {
    return customer;
  }

  /**
   * Trả các dòng của đơn hàng.
   */
  public List<OrderItem> getItems() {
    return Collections.unmodifiableList(items);
  }

  /**
   * Trả địa chỉ giao hàng.
   */
  public Address getShippingAddress() {
    return shippingAddress;
  }

  /**
   * Trả voucher của đơn, có thể null.
   */
  public Voucher getVoucher() {
    return voucher;
  }

  /**
   * Trả tiền hàng trước giảm giá/phí giao.
   */
  public Money getSubtotal() {
    return subtotal;
  }

  /**
   * Trả số tiền được giảm.
   */
  public Money getDiscount() {
    return discount;
  }

  /**
   * Trả phí giao hàng.
   */
  public Money getShippingFee() {
    return shippingFee;
  }

  /**
   * Trả thông tin thanh toán.
   */
  public Payment getPayment() {
    return payment;
  }

  /**
   * Trả thời điểm tạo.
   */
  public Instant getCreatedAt() {
    return createdAt;
  }

  /**
   * Trả trạng thái hiện tại.
   */
  public OrderStatus getStatus() {
    return status;
  }

  /** A completed checkout is a personal purchase signal while the order remains valid. */
  public boolean isConfirmedPurchase() {
    return status == OrderStatus.CONFIRMED || status == OrderStatus.SHIPPING || status == OrderStatus.DELIVERED;
  }

  /** Global completed-sales statistics require delivery and payment. */
  public boolean isSettledPurchase() {
    return status == OrderStatus.DELIVERED && payment.isPaid();
  }

  /**
   * Trả vận đơn, có thể null khi chưa tạo.
   */
  public Shipment getShipment() {
    return shipment;
  }

  /**
   * Tạo khóa chống thu trùng cho lần thanh toán hiện tại; dịch vụ đặt hàng và bộ đối soát dùng chung khóa này.
   */
  public String paymentKey() {
    return "order:" + getId() + ":payment:" + payment.getAttempt();
  }

  /**
   * Trả thời điểm bắt đầu lần thu/hoàn tiền gần nhất, null nếu chưa có.
   */
  public Instant getPendingSince() {
    return pendingSince;
  }

  /**
   * Kiểm tra đơn đang chờ kết quả thu tiền hoặc hoàn tiền từ nhà cung cấp lâu hơn mốc cho trước.
   */
  public boolean isAwaitingProvider(Instant cutoff) {
    PaymentStatus current = payment.getStatus();
    return (current == PaymentStatus.PROCESSING || current == PaymentStatus.REFUNDING)
        && pendingSince != null
        && !pendingSince.isAfter(cutoff);
  }

  /**
   * Cho client biết đơn hàng đang thuộc chế độ DEMO.
   */
  public String getMode() {
    return "DEMO";
  }
}

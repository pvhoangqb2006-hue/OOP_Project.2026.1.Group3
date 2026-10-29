package group3.domain.order;

import group3.domain.account.Address;
import group3.domain.account.Customer;
import group3.domain.common.BaseEntity;
import group3.domain.promotion.Voucher;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.time.*;
import java.util.*;

/** Aggregate owns stock reservation, payment/state invariants and immutable price lines. */
public final class Order extends BaseEntity {
  public static final Money SHIPPING_FEE = Money.of(30000), FREE_SHIPPING_FROM = Money.of(500000);
  private final Customer customer;
  private final List<OrderItem> items;
  private final Address shippingAddress;
  private final Voucher voucher;
  private final Money subtotal, discount, shippingFee;
  private final Payment payment;
  private final Instant createdAt;
  private final long cartRevision;
  private final Instant quoteExpiresAt;
  private OrderStatus status = OrderStatus.PENDING;
  private Shipment shipment;
  private boolean reserved, saleRecorded, reversalInProgress, shippingInProgress;

  private Order(
      Customer customer,
      Address address,
      PaymentMethod method,
      Voucher voucher,
      Instant now,
      Instant quoteExpiresAt) {
    this.customer = customer;
    this.shippingAddress = Guard.notNull(address, "Address");
    this.voucher = voucher;
    this.createdAt = now;
    this.quoteExpiresAt = quoteExpiresAt;
    this.cartRevision = customer.getCart().getRevision();
    this.items =
        customer.getCart().getItems().stream()
            .map(i -> new OrderItem(i.getVariant(), i.getQuantity()))
            .toList();
    if (items.isEmpty()) throw new BusinessRuleException("EMPTY_CART");
    Money total = Money.ZERO;
    for (OrderItem item : items) total = total.plus(item.getSubtotal());
    this.subtotal = total;
    this.discount =
        voucher == null
            ? Money.ZERO
            : voucher.calculateDiscount(subtotal, now.atZone(ZoneOffset.UTC).toLocalDate());
    this.shippingFee = subtotal.isLessThan(FREE_SHIPPING_FROM) ? SHIPPING_FEE : Money.ZERO;
    this.payment = new Payment(method, subtotal.minus(discount).plus(shippingFee));
  }

  public static Order prepare(
      Customer customer,
      Address address,
      PaymentMethod method,
      Voucher voucher,
      Instant now,
      Instant quoteExpiresAt) {
    Guard.notNull(customer, "Customer").ensureActive();
    return new Order(
        customer, address, Guard.notNull(method, "Method"), voucher, now, quoteExpiresAt);
  }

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
    for (OrderItem item : items) item.getVariant().decreaseStock(item.getQuantity());
    if (voucher != null) voucher.use();
    reserved = true;
  }

  public void beginPayment(Instant now) {
    if (status != OrderStatus.PENDING || reversalInProgress)
      throw new ConflictException("INVALID_ORDER_STATE");
    payment.begin();
    reserve(now);
  }

  public void paymentFailed() {
    payment.markFailed();
    releaseReservation(false);
  }

  public void confirm() {
    if (!reserved || payment.getMethod().isOnline() && !payment.isPaid())
      throw new BusinessRuleException("PAYMENT_REQUIRED");
    changeStatus(OrderStatus.CONFIRMED);
    for (OrderItem item : items) item.getVariant().getProduct().recordSale(item.getQuantity());
    saleRecorded = true;
    customer.addAddress(shippingAddress);
    customer.getCart().completePurchase(items);
  }

  public void beginShipping() {
    if (status != OrderStatus.CONFIRMED || shippingInProgress || reversalInProgress)
      throw new ConflictException("INVALID_ORDER_STATE");
    shippingInProgress = true;
  }

  public void shippingFailed() {
    shippingInProgress = false;
  }

  public void ship(Shipment shipment) {
    if (!shippingInProgress || reversalInProgress)
      throw new ConflictException("INVALID_ORDER_STATE");
    Guard.notNull(shipment, "Shipment");
    changeStatus(OrderStatus.SHIPPING);
    this.shipment = shipment;
    shippingInProgress = false;
  }

  public void deliver() {
    changeStatus(OrderStatus.DELIVERED);
    if (!payment.getMethod().isOnline()) payment.markPaid("COD-" + getId());
  }

  public void beginReversal() {
    if (reversalInProgress || shippingInProgress || payment.getStatus() == PaymentStatus.PROCESSING)
      throw new ConflictException("OPERATION_IN_PROGRESS");
    if (!canCancel() && status != OrderStatus.DELIVERED)
      throw new ConflictException("INVALID_ORDER_STATE");
    payment.beginRefund();
    reversalInProgress = true;
  }

  public void reversalFailed() {
    payment.refundFailed();
    reversalInProgress = false;
  }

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

  public void refund() {
    if (payment.getStatus() != PaymentStatus.REFUNDED)
      throw new BusinessRuleException("REFUND_REQUIRED");
    changeStatus(OrderStatus.REFUNDED);
    releaseReservation(false);
    reversalInProgress = false;
  }

  private void releaseReservation(boolean returnVoucher) {
    if (reserved) {
      for (OrderItem item : items) {
        item.getVariant().increaseStock(item.getQuantity());
        if (saleRecorded) item.getVariant().getProduct().recordReturn(item.getQuantity());
      }
      if (voucher != null && (!saleRecorded || returnVoucher)) voucher.giveBack();
      reserved = false;
      saleRecorded = false;
    }
  }

  public boolean canCancel() {
    return status.canChangeTo(OrderStatus.CANCELLED);
  }

  public boolean belongsTo(Customer user) {
    return customer.equals(user);
  }

  private void changeStatus(OrderStatus next) {
    if (!status.canChangeTo(next)) throw new ConflictException("INVALID_ORDER_STATE");
    status = next;
  }

  public Money getTotal() {
    return payment.getAmount();
  }

  public Customer getCustomer() {
    return customer;
  }

  public List<OrderItem> getItems() {
    return items;
  }

  public Address getShippingAddress() {
    return shippingAddress;
  }

  public Voucher getVoucher() {
    return voucher;
  }

  public Money getSubtotal() {
    return subtotal;
  }

  public Money getDiscount() {
    return discount;
  }

  public Money getShippingFee() {
    return shippingFee;
  }

  public Payment getPayment() {
    return payment;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public OrderStatus getStatus() {
    return status;
  }

  public Shipment getShipment() {
    return shipment;
  }

  public String getMode() {
    return "DEMO";
  }
}

package group3.application.order;

import group3.application.idempotency.IdempotencyService;
import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.port.shipping.ShippingProvider;
import group3.application.security.AccessPolicy;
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
import java.time.*;
import java.util.*;

public final class OrderService {
  private final Repository<Order> orders;
  private final Repository<Voucher> vouchers;
  private final Repository<PriceQuote> quotes;
  private final UnitOfWork tx;
  private final AccessPolicy access;
  private final IdempotencyService idempotency;
  private final PaymentGateway gateway;
  private final ShippingProvider shipping;
  private final Clock clock;

  public OrderService(
      Repository<Order> orders,
      Repository<Voucher> vouchers,
      Repository<PriceQuote> quotes,
      UnitOfWork tx,
      AccessPolicy access,
      IdempotencyService idempotency,
      PaymentGateway gateway,
      ShippingProvider shipping,
      Clock clock) {
    this.orders = orders;
    this.vouchers = vouchers;
    this.quotes = quotes;
    this.tx = tx;
    this.access = access;
    this.idempotency = idempotency;
    this.gateway = gateway;
    this.shipping = shipping;
    this.clock = clock;
  }

  public Order placeOrder(
      String quoteToken,
      long revision,
      Address address,
      PaymentMethod method,
      String voucherCode,
      String key) {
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
                  "order.create",
                  key,
                  fingerprint,
                  () -> {
                    PriceQuote quote = quotes.getById(quoteToken);
                    quote.verify(customer, revision, clock.instant());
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
                            quote.getExpiresAt());
                    if (!method.isOnline()) {
                      order.reserve(clock.instant());
                      order.confirm();
                    }
                    orders.insert(order);
                    return order;
                  });
            });
    if (result.replay()) {
      if (method.isOnline()
          && (result.value().getPayment().getStatus() == PaymentStatus.UNPAID
              || result.value().getPayment().getStatus() == PaymentStatus.PROCESSING))
        throw new ConflictException("OPERATION_IN_PROGRESS");
      return result.value();
    }
    if (method.isOnline()) {
      processPayment(result.value().getId());
      return tx.write(
          () -> {
            Order current = orders.getById(result.value().getId());
            idempotency.complete(current.getCustomer().getId(), "order.create", key, current);
            return current;
          });
    }
    return result.value();
  }

  private record PaymentCommand(String orderId, Money amount, PaymentMethod method, String key) {}

  public boolean processPayment(String id) {
    PaymentCommand command =
        tx.write(
            () -> {
              Order order = own(id);
              if (order.getPayment().isPaid()) return null;
              if (!order.getPayment().getMethod().isOnline())
                throw new BusinessRuleException("ONLINE_PAYMENT_REQUIRED");
              order.beginPayment(clock.instant());
              orders.save(order);
              return new PaymentCommand(
                  id,
                  order.getTotal(),
                  order.getPayment().getMethod(),
                  "order:" + id + ":payment:" + order.getPayment().getAttempt());
            });
    if (command == null) return true;
    String transactionId;
    try {
      transactionId = gateway.charge(command.amount(), command.method(), command.key());
    } catch (PaymentDeclinedException decline) {
      tx.run(
          () -> {
            Order order = orders.getById(id);
            order.paymentFailed();
            orders.save(order);
          });
      return false;
    }
    // Unknown outcomes remain PROCESSING; never release stock or charge with a new key blindly.
    tx.run(
        () -> {
          Order order = orders.getById(id);
          order.getPayment().markPaid(transactionId);
          order.confirm();
          orders.save(order);
        });
    return true;
  }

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

  public Order viewOrderDetails(String id) {
    return tx.read(() -> own(id));
  }

  public List<Order> viewAllOrders() {
    return tx.read(
        () -> {
          access.staff();
          return orders.findAll().stream().sorted(newestFirst()).toList();
        });
  }

  public void cancelOrder(String id) {
    record Reversal(String transaction, Money amount) {}
    Reversal reversal =
        tx.write(
            () -> {
              Order order = own(id);
              if (order.getStatus() == OrderStatus.CANCELLED) return null;
              if (!order.canCancel()) throw new ConflictException("INVALID_ORDER_STATE");
              if (order.getPayment().isPaid()) {
                order.beginReversal();
                orders.save(order);
                return new Reversal(order.getPayment().getTransactionId(), order.getTotal());
              }
              order.cancel();
              orders.save(order);
              return null;
            });
    if (reversal == null) return;
    try {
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

  private Order own(String id) {
    Customer customer = access.customer();
    Order order = orders.getById(id);
    if (!order.belongsTo(customer)) throw new NotFoundException("RESOURCE_NOT_FOUND");
    return order;
  }

  private Voucher findVoucher(String code) {
    return vouchers.findAll().stream()
        .filter(v -> v.getCode().equalsIgnoreCase(Guard.notBlank(code, "Voucher")))
        .findFirst()
        .orElseThrow(() -> new NotFoundException("VOUCHER_NOT_FOUND"));
  }

  private static Comparator<Order> newestFirst() {
    return Comparator.comparing(Order::getCreatedAt).reversed().thenComparing(Order::getId);
  }
}

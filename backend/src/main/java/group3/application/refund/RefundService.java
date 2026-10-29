package group3.application.refund;

import group3.application.port.payment.PaymentGateway;
import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Customer;
import group3.domain.account.Manager;
import group3.domain.approval.RequestStatus;
import group3.domain.order.Order;
import group3.domain.order.PaymentStatus;
import group3.domain.refund.RefundRequest;
import group3.shared.exception.ConflictException;
import group3.shared.exception.NotFoundException;
import group3.shared.exception.PaymentDeclinedException;
import group3.shared.money.Money;
import java.util.*;

public final class RefundService {
  private final Repository<RefundRequest> refunds;
  private final Repository<Order> orders;
  private final PaymentGateway gateway;
  private final UnitOfWork tx;
  private final AccessPolicy access;

  public RefundService(
      Repository<RefundRequest> refunds,
      Repository<Order> orders,
      PaymentGateway gateway,
      UnitOfWork tx,
      AccessPolicy access) {
    this.refunds = refunds;
    this.orders = orders;
    this.gateway = gateway;
    this.tx = tx;
    this.access = access;
  }

  public RefundRequest requestRefund(String orderId, String reason) {
    return tx.write(
        () -> {
          Customer customer = access.customer();
          Order order = orders.getById(orderId);
          if (!order.belongsTo(customer)) throw new NotFoundException("RESOURCE_NOT_FOUND");
          if (refunds.findAll().stream()
              .anyMatch(r -> r.getOrder().equals(order) && r.getStatus() != RequestStatus.REJECTED))
            throw new ConflictException("REFUND_EXISTS");
          RefundRequest request = new RefundRequest(order, reason);
          refunds.insert(request);
          return request;
        });
  }

  public List<RefundRequest> viewRefundRequests() {
    return tx.read(
        () -> {
          access.manager();
          return refunds.findAll();
        });
  }

  public void approveRefund(String id, String note) {
    record Command(
        String orderId, String transaction, Money amount, boolean online, String reviewer) {}
    Command command =
        tx.write(
            () -> {
              Manager manager = access.manager();
              RefundRequest request = refunds.getById(id);
              if (!request.isPending()) throw new ConflictException("REFUND_ALREADY_PROCESSED");
              Order order = request.getOrder();
              order.beginReversal();
              orders.save(order);
              return new Command(
                  order.getId(),
                  order.getPayment().getTransactionId(),
                  order.getTotal(),
                  order.getPayment().getMethod().isOnline(),
                  manager.getId());
            });
    try {
      if (command.online()) gateway.refund(command.transaction(), command.amount(), "refund:" + id);
    } catch (PaymentDeclinedException e) {
      tx.run(() -> orders.getById(command.orderId()).reversalFailed());
      throw e;
    }
    tx.run(
        () -> {
          RefundRequest request = refunds.getById(id);
          Order order = orders.getById(command.orderId());
          order.getPayment().markRefunded();
          order.refund();
          request.approveById(command.reviewer(), note);
          orders.save(order);
          refunds.save(request);
        });
  }

  public void rejectRefund(String id, String reason) {
    tx.run(
        () -> {
          Manager manager = access.manager();
          RefundRequest request = refunds.getById(id);
          if (request.getOrder().getPayment().getStatus() == PaymentStatus.REFUNDING)
            throw new ConflictException("OPERATION_IN_PROGRESS");
          request.reject(manager, reason);
          refunds.save(request);
        });
  }
}

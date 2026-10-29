package group3.application.approval;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Manager;
import group3.domain.approval.ChangeRequest;
import group3.domain.catalog.Product;
import java.util.*;

public final class ApprovalService {
  private final Repository<ChangeRequest> requests;
  private final Repository<Product> products;
  private final UnitOfWork tx;
  private final AccessPolicy access;

  public ApprovalService(
      Repository<ChangeRequest> requests,
      Repository<Product> products,
      UnitOfWork tx,
      AccessPolicy access) {
    this.requests = requests;
    this.products = products;
    this.tx = tx;
    this.access = access;
  }

  public List<ChangeRequest> pending() {
    return tx.read(
        () -> {
          access.manager();
          return requests.findAll().stream().filter(ChangeRequest::isPending).toList();
        });
  }

  public void approve(String id) {
    tx.run(
        () -> {
          Manager manager = access.manager();
          ChangeRequest request = requests.getById(id);
          request.approve(manager);
          requests.save(request);
          products.save(request.getProduct());
        });
  }

  public void reject(String id, String reason) {
    tx.run(
        () -> {
          Manager manager = access.manager();
          ChangeRequest request = requests.getById(id);
          request.reject(manager, reason);
          requests.save(request);
          products.save(request.getProduct());
        });
  }
}

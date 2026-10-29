package group3.application.inventory;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.approval.ChangeRequest;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductVariant;
import group3.domain.catalog.StockChangeRequest;
import java.util.*;

public final class InventoryService {
  private final Repository<Product> products;
  private final Repository<ChangeRequest> requests;
  private final UnitOfWork tx;
  private final AccessPolicy access;

  public InventoryService(
      Repository<Product> products,
      Repository<ChangeRequest> requests,
      UnitOfWork tx,
      AccessPolicy access) {
    this.products = products;
    this.requests = requests;
    this.tx = tx;
    this.access = access;
  }

  public List<ProductVariant> manageStorage() {
    return tx.read(
        () -> {
          access.staff();
          return products.findAll().stream()
              .filter(Product::isOnSale)
              .flatMap(p -> p.getVariants().stream())
              .toList();
        });
  }

  public StockChangeRequest updateStock(String productId, String variantId, int quantity) {
    return tx.write(
        () -> {
          StockChangeRequest request =
              StockChangeRequest.updateStock(
                  access.staff(), products.getById(productId).getVariant(variantId), quantity);
          requests.insert(request);
          return request;
        });
  }

  public StockChangeRequest requestProducts(
      String productId, String variantId, int quantity, String supplier) {
    return tx.write(
        () -> {
          StockChangeRequest request =
              StockChangeRequest.requestProducts(
                  access.staff(),
                  products.getById(productId).getVariant(variantId),
                  quantity,
                  supplier);
          requests.insert(request);
          return request;
        });
  }
}

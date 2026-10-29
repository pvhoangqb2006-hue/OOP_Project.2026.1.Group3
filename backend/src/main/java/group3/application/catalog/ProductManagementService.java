package group3.application.catalog;

import group3.application.port.persistence.Repository;
import group3.application.port.persistence.UnitOfWork;
import group3.application.security.AccessPolicy;
import group3.domain.account.Staff;
import group3.domain.approval.ChangeRequest;
import group3.domain.catalog.Category;
import group3.domain.catalog.PriceChangeRequest;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductChangeRequest;
import group3.shared.exception.BusinessRuleException;
import group3.shared.exception.ConflictException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;
import java.util.*;

public final class ProductManagementService {
  private final Repository<Product> products;
  private final Repository<Category> categories;
  private final Repository<ChangeRequest> requests;
  private final UnitOfWork tx;
  private final AccessPolicy access;

  public ProductManagementService(
      Repository<Product> products,
      Repository<Category> categories,
      Repository<ChangeRequest> requests,
      UnitOfWork tx,
      AccessPolicy access) {
    this.products = products;
    this.categories = categories;
    this.requests = requests;
    this.tx = tx;
    this.access = access;
  }

  public ProductChangeRequest addProduct(
      String name,
      String description,
      String brand,
      String categoryId,
      Money price,
      List<String> sizes,
      List<String> colors,
      int stock) {
    return tx.write(
        () -> {
          Staff staff = access.staff();
          Guard.notNull(sizes, "Sizes");
          Guard.notNull(colors, "Colors");
          Product product =
              new Product(name, description, brand, categories.getById(categoryId), price);
          for (String size : sizes)
            for (String color : colors) product.addVariant(size, color, stock);
          ProductChangeRequest request = ProductChangeRequest.add(staff, product);
          products.insert(product);
          requests.insert(request);
          return request;
        });
  }

  public ProductChangeRequest updateProduct(
      String id, String name, String description, String brand, String categoryId) {
    return tx.write(
        () -> {
          ProductChangeRequest request =
              ProductChangeRequest.update(
                  access.staff(),
                  products.getById(id),
                  name,
                  description,
                  brand,
                  categories.getById(categoryId));
          requests.insert(request);
          return request;
        });
  }

  public ProductChangeRequest removeProduct(String id) {
    return tx.write(
        () -> {
          ProductChangeRequest request =
              ProductChangeRequest.remove(access.staff(), products.getById(id));
          requests.insert(request);
          return request;
        });
  }

  public PriceChangeRequest managePrice(String id, Money price) {
    return tx.write(
        () -> {
          PriceChangeRequest request =
              new PriceChangeRequest(access.staff(), products.getById(id), price);
          requests.insert(request);
          return request;
        });
  }

  public void addProductImage(String id, String url) {
    tx.run(
        () -> {
          access.staff();
          Product p = products.getById(id);
          p.addImage(url);
          products.save(p);
        });
  }

  public void removeProductImage(String id, String url) {
    tx.run(
        () -> {
          access.staff();
          Product p = products.getById(id);
          p.removeImage(url);
          products.save(p);
        });
  }

  public Category addCategory(String name) {
    return tx.write(
        () -> {
          access.staff();
          uniqueName(name, null);
          Category category = new Category(name);
          categories.insert(category);
          return category;
        });
  }

  public void renameCategory(String id, String name) {
    tx.run(
        () -> {
          access.staff();
          Category category = categories.getById(id);
          uniqueName(name, id);
          category.rename(name);
          categories.save(category);
        });
  }

  public void deleteCategory(String id) {
    tx.run(
        () -> {
          access.staff();
          Category category = categories.getById(id);
          if (products.findAll().stream().anyMatch(p -> p.getCategory().equals(category)))
            throw new BusinessRuleException("CATEGORY_IN_USE");
          categories.delete(category);
        });
  }

  private void uniqueName(String name, String excludedId) {
    String normalized = Guard.notBlank(name, "Category");
    if (categories.findAll().stream()
        .anyMatch(c -> !c.getId().equals(excludedId) && c.getName().equalsIgnoreCase(normalized)))
      throw new ConflictException("CATEGORY_EXISTS");
  }
}

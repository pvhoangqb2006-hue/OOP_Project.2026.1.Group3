package group3.domain.catalog;

import group3.domain.account.Staff;
import group3.domain.approval.ChangeRequest;
import group3.shared.exception.BusinessRuleException;
import group3.shared.money.Money;
import group3.shared.validation.Guard;

public class PriceChangeRequest extends ChangeRequest {

  private final Product product;
  private final long expectedRevision;
  private final Money oldPrice;
  private final Money newPrice;

  public PriceChangeRequest(Staff requester, Product product, Money newPrice) {
    super(requester);
    this.product = Guard.notNull(product, "Sản phẩm");
    this.expectedRevision = product.getRevision();
    this.oldPrice = product.getPrice();
    this.newPrice = Guard.positive(newPrice, "Giá mới");
    if (newPrice.equals(oldPrice)) {
      throw new BusinessRuleException("Giá mới phải khác giá hiện tại");
    }
  }

  @Override
  public Product getProduct() {
    return product;
  }

  public Money getOldPrice() {
    return oldPrice;
  }

  public Money getNewPrice() {
    return newPrice;
  }

  @Override
  public String getDescription() {
    return "Đổi giá " + product.getName() + ": " + oldPrice + " → " + newPrice;
  }

  @Override
  protected void apply() {
    if (product.getRevision() != expectedRevision)
      throw new group3.shared.exception.ConflictException("CATALOG_CHANGED");
    product.changePrice(newPrice);
  }
}

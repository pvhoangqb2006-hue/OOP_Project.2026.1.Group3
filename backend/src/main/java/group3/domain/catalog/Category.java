package group3.domain.catalog;

import group3.domain.common.BaseEntity;
import group3.shared.validation.Guard;

public class Category extends BaseEntity {

  private String name;

  public Category(String name) {
    super();
    this.name = Guard.notBlank(name, "Tên danh mục");
  }

  public String getName() {
    return name;
  }

  public void rename(String name) {
    this.name = Guard.notBlank(name, "Tên danh mục");
  }

  @Override
  public String toString() {
    return name;
  }
}

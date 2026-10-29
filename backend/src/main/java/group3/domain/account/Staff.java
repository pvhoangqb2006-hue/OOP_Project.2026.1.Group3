package group3.domain.account;

import group3.shared.validation.Guard;

public class Staff extends User {

  private String position;

  public Staff(String email, String password, String fullName, String phone, String position) {
    super(email, password, fullName, phone);
    this.position = Guard.notBlank(position, "Chức vụ");
  }

  @Override
  public Role getRole() {
    return Role.STAFF;
  }

  public String getPosition() {
    return position;
  }

  public void changePosition(String position) {
    this.position = Guard.notBlank(position, "Chức vụ");
  }
}

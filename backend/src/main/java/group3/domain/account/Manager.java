package group3.domain.account;

public class Manager extends Staff {

  public Manager(String email, String password, String fullName, String phone, String position) {
    super(email, password, fullName, phone, position);
  }

  @Override
  public Role getRole() {
    return Role.MANAGER;
  }
}

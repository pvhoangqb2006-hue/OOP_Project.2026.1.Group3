package group3.domain.account;

import group3.domain.cart.Cart;
import group3.shared.validation.Guard;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Customer extends User {

  private final Cart cart = new Cart();
  private final List<Address> addresses = new ArrayList<>();

  public Customer(String email, String password, String fullName, String phone) {
    super(email, password, fullName, phone);
  }

  @Override
  public Role getRole() {
    return Role.CUSTOMER;
  }

  public Cart getCart() {
    return cart;
  }

  public void addAddress(Address address) {
    Guard.notNull(address, "Địa chỉ");
    if (!addresses.contains(address)) {
      addresses.add(address);
    }
  }

  public List<Address> getAddresses() {
    return Collections.unmodifiableList(addresses);
  }
}

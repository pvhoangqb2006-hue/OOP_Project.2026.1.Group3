package group3.domain.account;

import group3.shared.validation.Guard;

public record Address(String receiverName, String phone, String street, String city)
    implements java.io.Serializable {

  public Address {
    receiverName = Guard.notBlank(receiverName, "Tên người nhận");
    phone = Guard.phone(phone);
    street = Guard.notBlank(street, "Địa chỉ");
    city = Guard.notBlank(city, "Tỉnh/thành phố");
  }

  @Override
  public String toString() {
    return receiverName + " - " + phone + " - " + street + ", " + city;
  }
}

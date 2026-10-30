package group3.domain.account;

import group3.shared.validation.Guard;

/**
 * Đối tượng giá trị bất biến lưu địa chỉ nhận hàng. Record tự sinh các hàm đọc, equals() và hashCode();
 * constructor kiểm tra dữ liệu đầu vào.
 *
 * @param receiverName Tên người nhận.
 * @param phone Số điện thoại liên hệ.
 * @param street Địa chỉ đường/phố, số nhà.
 * @param city Tỉnh hoặc thành phố nhận hàng.
 */
public record Address(String receiverName, String phone, String street, String city)
    implements java.io.Serializable {

  /**
   * Compact constructor kiểm tra và chuẩn hóa mọi thành phần trước khi record gán các trường bất biến.
   */
  public Address {
    receiverName = Guard.notBlank(receiverName, "Tên người nhận");
    phone = Guard.phone(phone);
    street = Guard.notBlank(street, "Địa chỉ");
    city = Guard.notBlank(city, "Tỉnh/thành phố");
  }

  /**
   * Ghép thông tin người nhận, điện thoại và địa chỉ thành chuỗi hiển thị.
   */
  @Override
  public String toString() {
    return receiverName + " - " + phone + " - " + street + ", " + city;
  }
}

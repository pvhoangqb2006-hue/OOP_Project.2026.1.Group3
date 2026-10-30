package group3.domain.account;

import group3.domain.cart.Cart;
import group3.shared.validation.Guard;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tài khoản khách hàng sở hữu một giỏ hàng và danh sách địa chỉ nhận hàng; kế thừa thông tin cá nhân và trạng
 * thái từ User.
 */
public class Customer extends User {
  // Phiên bản dữ liệu khi tạo snapshot bằng Java serialization.
  @java.io.Serial
  private static final long serialVersionUID = 1L;

  // Giỏ hàng gắn với khách hàng.
  private final Cart cart = new Cart();
  // Các địa chỉ nhận hàng đã lưu.
  private final ArrayList<Address> addresses = new ArrayList<>();

  /**
   * Khởi tạo tài khoản khách hàng; giỏ và danh sách địa chỉ được tạo cùng đối tượng.
   */
  public Customer(String email, String password, String fullName, String phone) {
    super(email, password, fullName, phone);
  }

  /**
   * Trả vai trò khách hàng.
   */
  @Override
  public Role getRole() {
    return Role.CUSTOMER;
  }

  /**
   * Trả giỏ hàng của khách hàng.
   */
  public Cart getCart() {
    return cart;
  }

  /**
   * Thêm địa chỉ hợp lệ nếu chưa có địa chỉ tương đương trong danh sách.
   */
  public void addAddress(Address address) {
    Guard.notNull(address, "Địa chỉ");
    if (!addresses.contains(address)) {
      addresses.add(address);
    }
  }

  /**
   * Trả danh sách chỉ đọc để bên ngoài không thêm/xóa địa chỉ trực tiếp.
   */
  public List<Address> getAddresses() {
    return Collections.unmodifiableList(addresses);
  }
}

package group3.presentation.console;

import group3.domain.account.AccountStatus;
import group3.domain.account.Address;
import group3.domain.account.Customer;
import group3.domain.account.Role;
import group3.domain.account.Staff;
import group3.domain.account.User;
import group3.domain.approval.ChangeRequest;
import group3.domain.cart.Cart;
import group3.domain.catalog.Category;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductFilter;
import group3.domain.catalog.ProductSort;
import group3.domain.catalog.ProductVariant;
import group3.domain.order.Order;
import group3.domain.order.OrderStatus;
import group3.domain.order.PaymentMethod;
import group3.domain.refund.RefundRequest;
import group3.shared.exception.AppException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.UUID;
import java.util.function.Function;

/**
 * Main kiểm tra tương tác toàn bộ backend bằng bàn phím. Menu chỉ điều phối nhập/xuất; mọi thao tác nghiệp
 * vụ và kiểm tra quyền đều chạy qua các service. Đăng xuất giữ dữ liệu để thử tiếp bằng vai trò khác.
 */
public final class BackendConsole {
  private final ConsoleBackend backend;
  private final ConsoleInput input;
  private final PrintStream out;

  public BackendConsole(ConsoleBackend backend, Scanner scanner, PrintStream out) {
    this.backend = backend;
    this.input = new ConsoleInput(scanner, out);
    this.out = out;
  }

  /** Chạy từ IDE bằng Run Java hoặc dùng script run-console.ps1 trong thư mục backend. */
  public static void main(String[] args) {
    // Đồng bộ byte nhập/xuất UTF-8, kể cả khi Run Java dùng mã hóa mặc định khác của Windows.
    try (Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8);
         PrintStream output = new PrintStream(System.out, true, StandardCharsets.UTF_8)) {
      new BackendConsole(new ConsoleBackend(Clock.systemUTC()), scanner, output).run();
    }
  }

  /** Vòng lặp ngoài: chọn tư cách, xác thực, vào menu rồi trở về khi đăng xuất. */
  public void run() {
    out.println("FASHION STORE - KIỂM TRA BACKEND CONSOLE (DEMO, dữ liệu RAM)");
    out.println("Tài khoản mẫu: customer@demo.local / staff@demo.local / manager@demo.local");
    out.println("Mật khẩu mẫu cho cả ba: Demo123!");
    out.println("Voucher: GIAM20K (giảm 20.000), GIAM10 (giảm 10%, tối đa 50.000), đơn từ 100.000 VND.");
    try {
      boolean running = true;
      while (running) {
        int choice = menu("BẠN MUỐN ĐĂNG NHẬP VỚI TƯ CÁCH GÌ?", "Khách hàng", "Nhân viên",
            "Quản lý", "Đăng ký khách hàng", "Xem cửa hàng không đăng nhập");
        switch (choice) {
          case 0 -> running = false;
          case 1, 2, 3 -> attempt(() -> login(Role.values()[choice - 1]));
          case 4 -> attempt(this::register);
          case 5 -> catalogMenu();
          default -> throw new IllegalStateException("Lựa chọn đã được kiểm tra.");
        }
      }
    } catch (NoSuchElementException endOfInput) {
      out.println("\nĐã kết thúc đầu vào.");
    } finally {
      backend.logout();
    }
    out.println("Đã thoát chương trình backend.");
  }

  private void login(Role role) {
    User user = backend.login(role, input.required("Email: "), input.required("Mật khẩu: "));
    out.println("Đăng nhập thành công: " + user.getFullName() + " - " + user.getRole().getLabel());
    try {
      if (role == Role.CUSTOMER) customerMenu();
      else employeeMenu(role == Role.MANAGER);
    } finally {
      backend.logout();
      out.println("Đã đăng xuất.");
    }
  }

  private void register() {
    User user = backend.accounts.register(input.required("Email mới: "), input.required("Mật khẩu: "),
        input.required("Họ tên: "), input.required("Điện thoại (10 số): "));
    out.println("Đăng ký thành công: " + user.getEmail() + ". Hãy chọn Khách hàng để đăng nhập.");
  }

  private void customerMenu() {
    while (true) {
      int choice = menu("KHÁCH HÀNG (0: Đăng xuất)", "Cửa hàng", "Hồ sơ / đổi mật khẩu",
          "Giỏ hàng / đặt hàng", "Đơn hàng / thanh toán lại / hủy / yêu cầu hoàn tiền");
      switch (choice) {
        case 0 -> { return; }
        case 1 -> catalogMenu();
        case 2 -> profileMenu();
        case 3 -> cartMenu();
        case 4 -> customerOrdersMenu();
        default -> throw new IllegalStateException();
      }
    }
  }

  private void employeeMenu(boolean manager) {
    List<String> actions = new java.util.ArrayList<>(List.of("Cửa hàng", "Hồ sơ / đổi mật khẩu",
        "Quản lý sản phẩm / giá / ảnh", "Quản lý danh mục", "Kho / yêu cầu nhập hàng",
        "Đơn hàng / giao hàng", "Tra cứu tài khoản"));
    if (manager) actions.addAll(List.of("Duyệt thay đổi sản phẩm / giá / kho", "Duyệt hoàn tiền",
        "Quản lý nhân viên", "Báo cáo bán hàng", "Mô phỏng cổng thanh toán"));
    while (true) {
      int choice = menu((manager ? "QUẢN LÝ" : "NHÂN VIÊN") + " (0: Đăng xuất)", actions.toArray(String[]::new));
      switch (choice) {
        case 0 -> { return; }
        case 1 -> catalogMenu();
        case 2 -> profileMenu();
        case 3 -> productMenu();
        case 4 -> categoryMenu();
        case 5 -> inventoryMenu();
        case 6 -> employeeOrdersMenu();
        case 7 -> userMenu(manager);
        case 8 -> approvalMenu();
        case 9 -> refundMenu();
        case 10 -> staffMenu();
        case 11 -> attempt(this::report);
        case 12 -> {
          boolean available = input.integer("Cổng thanh toán: 1. Hoạt động  0. Từ chối: ", 0, 1) == 1;
          backend.gateway.setAvailable(available);
          out.println("Đã đổi trạng thái cổng thanh toán mô phỏng.");
        }
        default -> throw new IllegalStateException();
      }
    }
  }

  private void profileMenu() {
    while (true) {
      int choice = menu("HỒ SƠ", "Xem hồ sơ và địa chỉ", "Sửa họ tên / điện thoại", "Đổi mật khẩu");
      if (choice == 0) return;
      attempt(() -> {
        switch (choice) {
          case 1 -> {
            User user = backend.accounts.viewProfile();
            out.println(describeUser(user));
            if (user instanceof Customer customer) customer.getAddresses().forEach(out::println);
          }
          case 2 -> {
            backend.accounts.editProfile(input.required("Họ tên mới: "), input.required("Điện thoại mới: "));
            out.println("Đã cập nhật hồ sơ.");
          }
          case 3 -> {
            backend.accounts.changePassword(input.required("Mật khẩu cũ: "), input.required("Mật khẩu mới: "));
            out.println("Đã đổi mật khẩu.");
          }
          default -> throw new IllegalStateException();
        }
      });
    }
  }

  private void catalogMenu() {
    while (true) {
      int choice = menu("CỬA HÀNG", "Xem sản phẩm", "Tìm kiếm", "Lọc sản phẩm", "Sắp xếp",
          "Chi tiết / biến thể / ảnh", "Sản phẩm mua cùng", "Sản phẩm tương tự", "Xem theo trang");
      if (choice == 0) return;
      attempt(() -> {
        switch (choice) {
          case 1 -> showProducts(backend.catalog.browseProducts());
          case 2 -> showProducts(backend.catalog.searchProducts(input.required("Từ khóa: ")));
          case 3 -> filterProducts();
          case 4 -> {
            ProductSort sort = pick(List.of(ProductSort.values()), value -> value.getLabel());
            if (sort != null) showProducts(backend.catalog.sortProducts(backend.catalog.browseProducts(), sort));
          }
          case 5, 6, 7 -> {
            Product product = pickProduct(false);
            if (product == null) return;
            if (choice == 5) showProduct(product);
            else if (choice == 6) showProducts(backend.catalog.viewRelatedProducts(product.getId()));
            else showProducts(backend.catalog.viewSimilarProducts(product.getId()));
          }
          case 8 -> {
            int limit = input.integer("Số sản phẩm/trang (1-50): ", 1, 50);
            String cursor = null;
            do {
              var page = backend.catalog.page(cursor, limit, null);
              showProducts(page.items());
              cursor = page.nextCursor();
            } while (cursor != null && input.integer("1. Trang tiếp  0. Dừng: ", 0, 1) == 1);
          }
          default -> throw new IllegalStateException();
        }
      });
    }
  }

  private void filterProducts() {
    ProductFilter filter = new ProductFilter();
    Category category = pick(backend.catalog.getCategories(), value -> value.getName());
    if (category != null) filter.category(category);
    String brand = input.line("Thương hiệu (trống: bỏ qua): ");
    String size = input.line("Kích cỡ (trống: bỏ qua): ");
    String color = input.line("Màu (trống: bỏ qua): ");
    if (!brand.isEmpty()) filter.brand(brand);
    if (!size.isEmpty()) filter.size(size);
    if (!color.isEmpty()) filter.color(color);
    if (input.integer("Lọc khoảng giá? 1. Có  0. Không: ", 0, 1) == 1)
      filter.priceBetween(input.money("Giá từ: "), input.money("Giá đến: "));
    showProducts(backend.catalog.filterProducts(filter));
  }

  private void cartMenu() {
    while (true) {
      int choice = menu("GIỎ HÀNG", "Xem giỏ / báo giá", "Thêm hoặc đặt lại số lượng SKU", "Xóa SKU", "Đặt hàng");
      if (choice == 0) return;
      attempt(() -> {
        switch (choice) {
          case 1 -> {
            var quoted = backend.carts.quotedCart();
            showCart(quoted.cart());
            out.println("Báo giá: " + quoted.quote().getId() + " | Hạn UTC: " + quoted.quote().getExpiresAt());
          }
          case 2 -> {
            ProductVariant variant = pickVariant(false);
            if (variant == null) return;
            int quantity = input.integer("Số lượng muốn có trong giỏ (1-99): ", 1, Cart.MAX_QUANTITY);
            Cart cart = backend.carts.viewCart();
            showCart(backend.carts.setQuantity(variant.getId(), quantity, cart.getRevision(), key()));
          }
          case 3 -> {
            Cart cart = backend.carts.viewCart();
            var line = pick(cart.getItems(), item -> item.getVariant().getLabel() + " x" + item.getQuantity());
            if (line != null) showCart(backend.carts.removeFromCart(line.getVariant().getId(), cart.getRevision(), key()));
          }
          case 4 -> checkout();
          default -> throw new IllegalStateException();
        }
      });
    }
  }

  private void checkout() {
    var quoted = backend.carts.quotedCart();
    showCart(quoted.cart());
    if (quoted.cart().isEmpty()) { out.println("Giỏ trống, hãy thêm sản phẩm."); return; }
    Address address = new Address(input.required("Người nhận: "), input.required("Điện thoại: "),
        input.required("Địa chỉ: "), input.required("Tỉnh/thành phố: "));
    PaymentMethod method = pick(List.of(PaymentMethod.values()), value -> value.getLabel());
    if (method == null) return;
    String voucher = input.line("Mã giảm giá (trống: không dùng): ");
    if (input.integer("Xác nhận đặt hàng? 1. Có  0. Hủy: ", 0, 1) == 0) return;
    Order order = backend.orders.placeOrder(quoted.quote().getId(), quoted.cart().getRevision(),
        address, method, voucher.isEmpty() ? null : voucher, key());
    out.println("Đã tạo đơn:");
    showOrder(order);
  }

  private void customerOrdersMenu() {
    while (true) {
      int choice = menu("ĐƠN HÀNG CỦA TÔI", "Danh sách", "Chi tiết", "Hủy đơn", "Thanh toán lại", "Yêu cầu hoàn tiền");
      if (choice == 0) return;
      attempt(() -> {
        if (choice == 1) { showOrders(backend.orders.viewOrders()); return; }
        Order order = pick(backend.orders.viewOrders(), BackendConsole::describeOrder);
        if (order == null) return;
        switch (choice) {
          case 2 -> showOrder(backend.orders.viewOrderDetails(order.getId()));
          case 3 -> {
            backend.orders.cancelOrder(order.getId());
            showOrder(backend.orders.viewOrderDetails(order.getId()));
          }
          case 4 -> {
            boolean paid = backend.orders.processPayment(order.getId());
            out.println(paid ? "Thanh toán thành công." : "Thanh toán bị từ chối; có thể thử lại khi cổng hoạt động.");
          }
          case 5 -> {
            var request = backend.refunds.requestRefund(order.getId(), input.required("Lý do hoàn tiền: "));
            out.println("Đã gửi yêu cầu hoàn tiền: " + request.getId());
          }
          default -> throw new IllegalStateException();
        }
      });
    }
  }

  private void productMenu() {
    while (true) {
      int choice = menu("QUẢN LÝ SẢN PHẨM", "Tất cả sản phẩm / trạng thái", "Đề xuất thêm", "Đề xuất sửa",
          "Đề xuất gỡ", "Đề xuất đổi giá", "Thêm ảnh", "Xóa ảnh");
      if (choice == 0) return;
      attempt(() -> {
        if (choice == 1) { showProducts(backend.catalog.browseAllProducts()); return; }
        if (choice == 2) { addProduct(); return; }
        Product product = pickProduct(true);
        if (product == null) return;
        switch (choice) {
          case 3 -> {
            String name = input.required("Tên mới: ");
            String description = input.line("Mô tả mới: ");
            String brand = input.required("Thương hiệu mới: ");
            Category category = pick(backend.catalog.getCategories(), value -> value.getName());
            if (category != null) submitted(backend.products.updateProduct(product.getId(), name, description, brand, category.getId()));
          }
          case 4 -> submitted(backend.products.removeProduct(product.getId()));
          case 5 -> submitted(backend.products.managePrice(product.getId(), input.money("Giá mới: ")));
          case 6 -> { backend.products.addProductImage(product.getId(), input.required("URL ảnh: ")); out.println("Đã thêm ảnh."); }
          case 7 -> {
            String url = pick(product.getImages(), Function.identity());
            if (url != null) { backend.products.removeProductImage(product.getId(), url); out.println("Đã xóa ảnh."); }
          }
          default -> throw new IllegalStateException();
        }
      });
    }
  }

  private void addProduct() {
    String name = input.required("Tên: ");
    String description = input.line("Mô tả: ");
    String brand = input.required("Thương hiệu: ");
    Category category = pick(backend.catalog.getCategories(), value -> value.getName());
    if (category == null) return;
    var price = input.money("Giá: ");
    List<String> sizes = csv(input.required("Kích cỡ, cách nhau bằng dấu phẩy (M,L): "));
    List<String> colors = csv(input.required("Màu, cách nhau bằng dấu phẩy (Đen,Trắng): "));
    int stock = input.integer("Tồn ban đầu mỗi biến thể: ", 0, Integer.MAX_VALUE);
    submitted(backend.products.addProduct(name, description, brand, category.getId(), price, sizes, colors, stock));
  }

  private void categoryMenu() {
    while (true) {
      int choice = menu("DANH MỤC", "Xem", "Thêm", "Đổi tên", "Xóa danh mục chưa dùng");
      if (choice == 0) return;
      attempt(() -> {
        if (choice == 1) { backend.catalog.getCategories().forEach(c -> out.println(c.getName() + " | " + c.getId())); return; }
        if (choice == 2) { out.println("Đã thêm: " + backend.products.addCategory(input.required("Tên: "))); return; }
        Category category = pick(backend.catalog.getCategories(), value -> value.getName());
        if (category == null) return;
        if (choice == 3) backend.products.renameCategory(category.getId(), input.required("Tên mới: "));
        else backend.products.deleteCategory(category.getId());
        out.println("Đã cập nhật danh mục.");
      });
    }
  }

  private void inventoryMenu() {
    while (true) {
      int choice = menu("KHO", "Xem tồn kho", "Đề xuất đặt lại tồn", "Đề xuất nhập thêm");
      if (choice == 0) return;
      attempt(() -> {
        if (choice == 1) { backend.inventory.manageStorage().forEach(v -> out.println(describeVariant(v))); return; }
        ProductVariant variant = pickVariant(true);
        if (variant == null) return;
        int quantity = input.integer(choice == 2 ? "Tồn mới: " : "Số lượng nhập: ", choice == 2 ? 0 : 1, Integer.MAX_VALUE);
        if (choice == 2) submitted(backend.inventory.updateStock(variant.getProduct().getId(), variant.getId(), quantity));
        else submitted(backend.inventory.requestProducts(variant.getProduct().getId(), variant.getId(), quantity,
            input.required("Nhà cung cấp: ")));
      });
    }
  }

  private void employeeOrdersMenu() {
    while (true) {
      int choice = menu("XỬ LÝ ĐƠN HÀNG", "Danh sách tất cả đơn", "Chi tiết", "Tạo vận đơn", "Xác nhận đã giao");
      if (choice == 0) return;
      attempt(() -> {
        if (choice == 1) { showOrders(backend.orders.viewAllOrders()); return; }
        Order order = pick(backend.orders.viewAllOrders(), BackendConsole::describeOrder);
        if (order == null) return;
        if (choice == 2) showOrder(order);
        else if (choice == 3) out.println("Vận đơn: " + backend.orders.createShipment(order.getId()).getTrackingNumber());
        else { backend.orders.updateOrderStatus(order.getId(), OrderStatus.DELIVERED); out.println("Đã xác nhận giao hàng."); }
      });
    }
  }

  private void userMenu(boolean manager) {
    while (true) {
      String[] actions = manager
          ? new String[]{"Tìm tài khoản", "Lọc vai trò / trạng thái", "Khóa", "Mở khóa", "Xóa khách hàng"}
          : new String[]{"Tìm tài khoản", "Lọc vai trò / trạng thái"};
      int choice = menu("TÀI KHOẢN", actions);
      if (choice == 0) return;
      attempt(() -> {
        if (choice == 1) {
          backend.userManagement.searchUsers(input.required("Từ khóa: ")).forEach(u -> out.println(describeUser(u)));
        } else if (choice == 2) {
          out.println("Vai trò (0: Tất cả):");
          Role role = pick(List.of(Role.values()), value -> value.getLabel());
          out.println("Trạng thái (0: Tất cả):");
          AccountStatus status = pick(List.of(AccountStatus.values()), value -> value.getLabel());
          backend.userManagement.filterUsers(role, status).forEach(u -> out.println(describeUser(u)));
        } else {
          User target = pick(backend.userManagement.filterUsers(null, null), BackendConsole::describeUser);
          if (target == null) return;
          switch (choice) {
            case 3 -> backend.userManagement.lockUser(target.getId());
            case 4 -> backend.userManagement.unlockUser(target.getId());
            case 5 -> backend.userManagement.deleteUser(target.getId());
            default -> throw new IllegalStateException();
          }
          out.println("Đã cập nhật tài khoản.");
        }
      });
    }
  }

  private void approvalMenu() {
    while (true) {
      int choice = menu("DUYỆT THAY ĐỔI", "Xem yêu cầu chờ", "Duyệt", "Từ chối");
      if (choice == 0) return;
      attempt(() -> {
        List<ChangeRequest> pending = backend.approvals.pending();
        if (choice == 1) { pending.forEach(r -> out.println(r.getId() + " | " + r.getDescription())); return; }
        ChangeRequest request = pick(pending, value -> value.getDescription());
        if (request == null) return;
        if (choice == 2) backend.approvals.approve(request.getId());
        else backend.approvals.reject(request.getId(), input.required("Lý do từ chối: "));
        out.println("Đã xử lý yêu cầu.");
      });
    }
  }

  private void refundMenu() {
    while (true) {
      int choice = menu("HOÀN TIỀN", "Xem mọi yêu cầu", "Duyệt hoàn tiền", "Từ chối");
      if (choice == 0) return;
      attempt(() -> {
        List<RefundRequest> rows = backend.refunds.viewRefundRequests();
        Function<RefundRequest, String> label = r -> r.getOrder().getId() + " | " + r.getReason() + " | " + r.getStatus().getLabel();
        if (choice == 1) { rows.forEach(r -> out.println(label.apply(r))); return; }
        RefundRequest request = pick(rows.stream().filter(value -> value.isPending()).toList(), label);
        if (request == null) return;
        if (choice == 2) backend.refunds.approveRefund(request.getId(), input.line("Ghi chú: "));
        else backend.refunds.rejectRefund(request.getId(), input.required("Lý do từ chối: "));
        out.println("Đã xử lý yêu cầu hoàn tiền.");
      });
    }
  }

  private void staffMenu() {
    while (true) {
      int choice = menu("NHÂN SỰ", "Xem nhân viên", "Thêm nhân viên", "Sửa nhân viên", "Xóa nhân viên");
      if (choice == 0) return;
      attempt(() -> {
        if (choice == 1) { backend.userManagement.viewStaff().forEach(u -> out.println(describeUser(u))); return; }
        if (choice == 2) {
          Staff staff = backend.userManagement.addStaff(input.required("Email: "), input.required("Mật khẩu: "),
              input.required("Họ tên: "), input.required("Điện thoại: "), input.required("Chức vụ: "));
          out.println("Đã tạo nhân viên: " + staff.getEmail());
          return;
        }
        Staff staff = pick(backend.userManagement.viewStaff(), BackendConsole::describeUser);
        if (staff == null) return;
        if (choice == 3) backend.userManagement.updateStaff(staff.getId(), input.required("Họ tên mới: "),
            input.required("Điện thoại mới: "), input.required("Chức vụ mới: "));
        else backend.userManagement.removeStaff(staff.getId());
        out.println("Đã cập nhật nhân viên.");
      });
    }
  }

  private void report() {
    var report = backend.reports.viewReport(input.date("Từ ngày UTC (yyyy-MM-dd): "), input.date("Đến ngày UTC: "));
    out.printf("Tổng đơn: %d | Đã giao: %d | Đã hủy: %d%n", report.totalOrders(), report.deliveredOrders(), report.cancelledOrders());
    out.println("Doanh thu: " + report.revenue() + " | Đã hoàn: " + report.refundedAmount());
    out.println("Bán chạy:");
    report.bestSellers().values().forEach(p -> out.println(p.title() + " | " + p.articleId() + " | " + p.quantity()));
    out.println("Tồn thấp (<=5):");
    report.lowStockVariants().forEach(v -> out.println(describeVariant(v)));
  }

  private int menu(String title, String... options) {
    out.println("\n--- " + title + " ---");
    for (int i = 0; i < options.length; i++) out.println((i + 1) + ". " + options[i]);
    out.println("0. Quay lại / thoát");
    return input.integer("Chọn: ", 0, options.length);
  }

  /** Chọn bằng số thứ tự, không bắt người dùng sao chép UUID; 0 luôn hủy lựa chọn. */
  private <T> T pick(List<T> values, Function<T, String> label) {
    if (values.isEmpty()) { out.println("Danh sách trống."); return null; }
    for (int i = 0; i < values.size(); i++) out.println((i + 1) + ". " + label.apply(values.get(i)));
    int index = input.integer("Chọn số thứ tự (0: bỏ qua/quay lại): ", 0, values.size());
    return index == 0 ? null : values.get(index - 1);
  }

  private Product pickProduct(boolean all) {
    return pick(all ? backend.catalog.browseAllProducts() : backend.catalog.browseProducts(), BackendConsole::describeProduct);
  }

  private ProductVariant pickVariant(boolean all) {
    Product product = pickProduct(all);
    return product == null ? null : pick(product.getVariants(), BackendConsole::describeVariant);
  }

  private void showProducts(List<Product> products) {
    if (products.isEmpty()) out.println("Không có sản phẩm phù hợp.");
    products.forEach(p -> out.println(describeProduct(p)));
  }

  private void showProduct(Product product) {
    out.println(describeProduct(product));
    out.println("Mô tả: " + product.getDescription() + " | Thương hiệu: " + product.getBrand() + " | Danh mục: " + product.getCategory());
    backend.catalog.viewProductVariants(product.getId()).forEach(v -> out.println(describeVariant(v)));
    out.println("Ảnh: " + backend.catalog.inspectProductImages(product.getId()));
  }

  private void showCart(Cart cart) {
    out.println("Giỏ: " + cart.getId() + " | Revision: " + cart.getRevision());
    cart.getItems().forEach(i -> out.println(i.getVariant().getLabel() + " x" + i.getQuantity() + " = " + i.getSubtotal()));
    out.println("Tiền hàng: " + cart.getTotal());
  }

  private void showOrders(List<Order> orders) {
    if (orders.isEmpty()) out.println("Chưa có đơn hàng.");
    orders.forEach(o -> out.println(describeOrder(o)));
  }

  private void showOrder(Order order) {
    out.println(describeOrder(order));
    order.getItems().forEach(i -> out.println(i.getProductName() + " | " + i.getVariant().getLabel()
        + " | " + i.getUnitPrice() + " x" + i.getQuantity() + " = " + i.getSubtotal()));
    out.println("Tiền hàng: " + order.getSubtotal() + " | Giảm: " + order.getDiscount() + " | Phí giao: " + order.getShippingFee());
    out.println("Nhận tại: " + order.getShippingAddress());
    if (order.getShipment() != null) out.println("Vận đơn: " + order.getShipment().getTrackingNumber());
  }

  private void submitted(ChangeRequest request) {
    out.println("Đã gửi yêu cầu chờ quản lý duyệt: " + request.getId() + " | " + request.getDescription());
  }

  private static String describeProduct(Product p) {
    return p.getName() + " | " + p.getPrice() + " | Tồn: " + p.getTotalStock() + " | " + p.getStatus().getLabel() + " | " + p.getId();
  }

  private static String describeVariant(ProductVariant v) {
    return v.getLabel() + " | Tồn: " + v.getStock() + " | SKU: " + v.getId();
  }

  private static String describeOrder(Order o) {
    return o.getId() + " | " + o.getStatus().getLabel() + " | " + o.getTotal()
        + " | " + o.getPayment().getMethod().getLabel() + " | " + o.getPayment().getStatus().getLabel();
  }

  private static String describeUser(User u) {
    return u.getFullName() + " | " + u.getEmail() + " | " + u.getPhone() + " | " + u.getRole().getLabel() + " | " + u.getStatus().getLabel();
  }

  private static String key() {
    return UUID.randomUUID().toString();
  }

  private static List<String> csv(String text) {
    return Arrays.stream(text.split(",")).map(value -> value.trim()).filter(s -> !s.isEmpty()).toList();
  }

  /** Lỗi nhập/nghiệp vụ được hiển thị và quay lại menu, không làm kết thúc phiên đang thử. */
  private void attempt(Runnable action) {
    try {
      action.run();
    } catch (AppException | IllegalArgumentException error) {
      out.println("Không thực hiện được: " + error.getMessage());
    }
  }
}

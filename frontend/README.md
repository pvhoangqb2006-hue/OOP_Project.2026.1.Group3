# Fashion Store Web

Module Maven `frontend` dùng các service từ module `backend`. Spring MVC dựng trang bằng Thymeleaf và phục vụ web cùng REST API trên một cổng.

- Controller và View Model nằm ở [src/main/java/group3/web](src/main/java/group3/web).
- Template nằm ở [src/main/resources/templates](src/main/resources/templates).
- CSS nằm ở [src/main/resources/static/store.css](src/main/resources/static/store.css).

## Chạy demo toàn cửa hàng

Dùng JDK 25 và chạy từ thư mục gốc của repo.

```sh
java frontend/src/main/java/group3/web/demo.java
```

Lệnh trên build ứng dụng và mở [cửa hàng](http://127.0.0.1:8080) với catalog mẫu trong bộ nhớ. Chế độ này chạy khi Docker đang tắt. Dữ liệu được tạo lại sau mỗi lần khởi động. Nếu cổng 8080 đang bận, terminal in cổng thay thế. Dùng `--port 8082` để chọn cổng, `--no-browser` để lấy URL trong terminal và Ctrl+C để dừng.

Trong VS Code, mở thư mục gốc rồi chọn **Fashion Store Web Demo** trong **Run and Debug**. Lệnh `python main.py --local-demo` cũng chạy demo trong bộ nhớ.

## Xem trước từng màn hình

Dùng một file [WebPreview.java](src/main/java/group3/web/WebPreview.java) và truyền tên màn hình. Ví dụ sau mở trang chi tiết của sản phẩm mẫu.

```sh
java frontend/src/main/java/group3/web/WebPreview.java product
```

| Màn hình | Tên truyền vào |
|---|---|
| Cửa hàng, chi tiết sản phẩm, yêu thích, giỏ | `shop`, `product`, `favorites`, `cart` |
| Đăng nhập, đăng ký, tài khoản | `login`, `register`, `account` |
| Checkout, danh sách đơn, chi tiết đơn, xác nhận, hoàn tiền | `checkout`, `orders`, `order`, `confirmation`, `refunds` |
| Trang lỗi | `problem` |

Preview tự chuẩn bị tài khoản, giỏ hàng hoặc đơn mẫu khi màn hình cần. Khi sửa HTML hoặc CSS trong `src/main/resources`, tải lại trang đang mở để xem thay đổi. Trong VS Code, chọn **Fashion Store Web Preview** rồi chọn màn hình. Preview chấp nhận `--port` và `--no-browser` như demo.

## Chạy với PostgreSQL

Để dùng dữ liệu mẫu lưu qua các lần chạy, mở Docker rồi chạy `java frontend/src/main/java/group3/web/demo.java --postgres`. Launcher dùng PostgreSQL cục bộ ở cổng 55432 và lưu mật khẩu vào file Git-ignored `.env.fashion-local`. Giữ file đó cùng volume PostgreSQL để dùng lại dữ liệu.

Để dùng PostgreSQL có sẵn, đặt `DB_URL`, `DB_USER` và `DB_PASSWORD` theo [hướng dẫn backend](../backend/README.md#postgresql-profile), rồi chạy `python main.py` từ gốc repo. Hợp đồng REST có tại `/openapi.yaml`.

## Build và kiểm thử

Từ gốc repo trên Windows, chạy `.\backend\mvnw.cmd clean verify`. Trên Linux và macOS, chạy `./backend/mvnw clean verify`. File chạy web được tạo tại `frontend/target/fashion-store-web.jar`.

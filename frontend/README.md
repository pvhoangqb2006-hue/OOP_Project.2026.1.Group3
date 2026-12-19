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

Khi có thư mục `data_demo/dataset_kcore_web`, launcher tự nạp `articles_kcore.csv`, `transactions_kcore.csv` và ảnh trong `images/` vào kho catalog trong bộ nhớ. Mã article, product code, phân tầng, màu và số lượt mua lấy từ dataset. Giá VND, size và tồn kho được mô phỏng ổn định vì hai file CSV không chứa các trường này.

Trong VS Code, mở thư mục gốc rồi chọn **Fashion Store Web Demo** trong **Run and Debug**. Lệnh `python main.py --local-demo` cũng chạy demo trong bộ nhớ.

## Kết nối qua LAN hoặc Tailscale

Mặc định launcher chỉ lắng nghe trên `127.0.0.1`. Thêm `--lan` để cho phép máy khác truy cập cùng cửa hàng và REST API:

```sh
java frontend/src/main/java/group3/web/demo.java --lan --port 8080
# Hoặc chạy cùng demo qua Python:
python main.py --local-demo --lan --port 8080
```

Trong VS Code, chọn **Fashion Store Web Demo (LAN)**. Trên máy khách, mở `http://<IP-máy-chủ>:8080/` (IP LAN hoặc IP Tailscale của máy chạy ứng dụng). Nếu bỏ `--port`, dùng cổng thực tế được in trong terminal. Máy chủ vẫn có thể truy cập qua `http://127.0.0.1:8080/`.

Trên Linux, dùng `hostname -I` để xem IP LAN hoặc `tailscale ip -4` để lấy IP Tailscale. Firewall và quyền truy cập Tailscale phải cho phép kết nối TCP tới cổng ứng dụng. Chỉ bật `--lan` trên mạng tin cậy: chế độ này lắng nghe trên mọi giao diện IPv4 (`0.0.0.0`) và dùng HTTP không mã hóa; không mở cổng ra Internet. WebPreview và PostgreSQL cục bộ vẫn chỉ truy cập được trên máy chủ.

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

Để dùng PostgreSQL trên máy khác, áp dụng các migration còn thiếu đến V008 trên máy chủ. Đặt `DB_URL`, `DB_USER` và `DB_PASSWORD` theo [hướng dẫn backend](../backend/README.md#postgresql-profile), rồi chạy `python main.py` từ gốc repo. Cửa hàng và API dùng cùng máy chủ PostgreSQL cho tài khoản, phiên và tương tác. Xem [hướng dẫn triển khai hệ thống gợi ý](../deployment/recommendation/DEPLOYMENT_GUIDE.md) để khởi động và kiểm thử model thật. Hợp đồng REST có tại `/openapi.yaml`.

Cả `java frontend/src/main/java/group3/web/demo.java --postgres --lan` và `python main.py --lan` đều hỗ trợ chia sẻ cửa hàng qua mạng. Với launcher Python, chỉ cổng gateway được chia sẻ; tiến trình Java bên trong vẫn lắng nghe trên loopback.

### Catalog H&M

Khi dùng dữ liệu H&M, đặt `FASHION_CATALOG_IMPORT_LIMIT` theo số mã hàng ban đầu muốn chọn trước khi chạy `python main.py`. Backend cũng nhập những mã hàng đang bán chung `product_code` để đủ lựa chọn màu. Backend chỉ nhập các sản phẩm có trạng thái `ACTIVE` và có biến thể đang bán với giá VND dương. Xem [quyền đọc các bảng nguồn](../backend/README.md#postgresql-profile).

Mỗi lần tải trang, menu đối chiếu `article_id` của các sản phẩm đã nhập với `products`, `product_types` và `staging_articles`. Cây danh mục đi từ `index_group_name` → `index_name` → nhóm sản phẩm → loại sản phẩm. Trang kết quả cho phép chọn tên mẫu, họa tiết, màu và kích cỡ. Menu và trang kết quả đếm mỗi `product_code` một lần trong nhánh đang xem. Sau khi lọc, cửa hàng chọn `article_id` nhỏ nhất của từng mẫu rồi mới sắp xếp và phân trang. Các mã hàng khác vẫn có thể xuất hiện khi chọn đúng màu, họa tiết hoặc kích cỡ. Sản phẩm không có `product_code` được tính riêng theo `article_id`.

Thay đổi nhóm hoặc họa tiết trong bảng nguồn sẽ xuất hiện khi tải lại trang. Tên, loại, màu, size và giá dùng dữ liệu đã nhập của cửa hàng để khớp với trang chi tiết và giỏ hàng. Trang chi tiết cho phép chuyển giữa các mã hàng chung `product_code`, hiển thị ảnh, giá và size của mã hàng được chọn. Khi khởi động lại, backend bổ sung các màu còn thiếu của những mẫu đã nhập. Để thêm mẫu mới, chạy lại bước nhập với giới hạn phù hợp. Nếu database demo không có `staging_articles`, menu dùng các nhóm và loại sản phẩm hiện có.

## Build và kiểm thử

Từ gốc repo trên Windows, chạy `.\backend\mvnw.cmd clean verify`. Trên Linux và macOS, chạy `./backend/mvnw clean verify`. File chạy web được tạo tại `frontend/target/fashion-store-web.jar`.

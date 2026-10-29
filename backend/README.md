# Backend

Backend Spring Boot trong một module Maven, package gốc `group3`. Source được tổ chức theo trách nhiệm OOP và chia tiếp theo nghiệp vụ; xem [bản đồ package và quy tắc đặt class](backend-design/10-package-structure.md).

## Cấu trúc

```text
backend/
├── src/main/java/group3/
│   ├── FashionStoreApplication.java
│   ├── configuration/       # application, persistence, integration, security, demo
│   ├── presentation/
│   │   ├── http/            # account, catalog, commerce, error, filter
│   │   └── contract/        # account, catalog, cart, order, common
│   ├── application/         # Use case: account, catalog, cart, order, inventory...
│   │   └── port/            # persistence, security, payment, shipping
│   ├── domain/              # account, catalog, cart, order, promotion, approval...
│   ├── infrastructure/      # persistence/memory, security, payment, shipping
│   └── shared/              # money, validation, exception, text, crypto
├── src/main/resources/application.properties
├── src/test/java/group3/    # Regression và HTTP integration tests
├── pom.xml
├── mvnw
└── mvnw.cmd
```

Java 25, Spring Boot 4.1.1 và Spring Security do Spring Boot quản lý. Các class domain không phụ thuộc Spring/JPA/HTTP; service dùng constructor injection và port để truy cập adapter.

Quy tắc tra cứu nhanh: đối tượng nghiệp vụ ở `domain/<nghiệp_vụ>`, service điều phối ở `application/<nghiệp_vụ>`, controller ở `presentation/http`, request/response ở `presentation/contract`. Các DTO là từng record riêng với hậu tố `Request`/`Response`; không còn file `ApiViews` gom toàn bộ DTO. `Repository` và `UnitOfWork` nằm ở `application/port/persistence`; adapter RAM nằm ở `infrastructure/persistence/memory`.

Đợt tổ chức lại ngày 29/10/2026 đã kiểm tra bằng `./mvnw clean verify`: 22 test pass (18 regression, 3 HTTP, 1 Spring context), executable JAR được đóng gói thành công. `FashionStoreApplication` là entry point thay cho entry point bị thiếu ở snapshot review 27/10. URL API và tên trường JSON được giữ nguyên.

## Chạy và kiểm tra

Từ thư mục `backend/`, cài Java 25 và cấu hình `JAVA_HOME`:

```powershell
.\mvnw.cmd spring-boot:run
```

```powershell
.\mvnw.cmd clean verify
```

Linux/macOS dùng `./mvnw`. Ứng dụng mở ở `http://localhost:8080`; Maven tạo executable JAR trong `target/`.

Profile mặc định là **demo**: dữ liệu chỉ ở RAM, mất khi restart; gateway thanh toán/vận chuyển là giả lập. Adapter này dùng snapshot và commit nguyên tử trong một JVM để kiểm tra nghiệp vụ. PostgreSQL, schema/migrations, model Python, event/profile/wishlist và các tiêu chí benchmark real-time vẫn thuộc phần triển khai tiếp theo. Khi chọn profile khác, cần cấu hình adapter tương ứng; không tự dùng RAM thay PostgreSQL.

Không có tài khoản quản lý tự đăng nhập hoặc mật khẩu mặc định trong source. Để có catalog mẫu và manager demo, bật seed bằng biến môi trường trước khi chạy:

```powershell
$env:FASHION_DEMO_SEED = 'true'
$env:FASHION_DEMO_ADMIN_EMAIL = 'manager@example.test'
$env:FASHION_DEMO_ADMIN_PASSWORD = 'choose-a-local-demo-password'
.\mvnw.cmd spring-boot:run
```

Seed chỉ bật ở profile demo và yêu cầu cả email/password. Catalog seed được ghi rõ là dữ liệu synthetic.

## HTTP API đã tích hợp

Base path `/api/v1`, JSON `snake_case`. Các endpoint sau đã có controller và gọi service trong module chính:

| Method | Path | Ghi chú |
| --- | --- | --- |
| POST | `/session` | Bootstrap cookie và CSRF; kiểm tra Origin khi browser gửi |
| POST | `/auth/register` | email, password, full_name, phone; cần CSRF |
| POST | `/auth/login` | email/password; đổi session ID và CSRF |
| POST | `/auth/logout` | Vô hiệu phiên cũ, tạo phiên anonymous mới |
| GET/PATCH | `/users/me` | Hồ sơ chính người đã đăng nhập |
| GET | `/catalog/articles` | limit 1..50, cursor và category tùy chọn |
| GET | `/catalog/articles/{article_id}` | Chi tiết cùng SKU/stock demo |
| GET | `/cart` | ETag, revision, quote_token và thời hạn quote |
| PUT/DELETE | `/cart/items/{sku_id}` | If-Match, Idempotency-Key; PUT nhận quantity tuyệt đối |
| POST | `/orders` | expected_cart_revision, quote_token, address, payment_method, voucher_code tùy chọn; Idempotency-Key |
| GET | `/orders`, `/orders/{order_id}` | Chỉ đơn của chính user; listing chưa có cursor |
| POST | `/orders/{order_id}/cancel` | Hủy theo state machine và quyền sở hữu |

Đây là phần API đang hoạt động; hợp đồng đầy đủ trong [04](backend-design/04-frontend-api.md) còn bao gồm các phần chưa triển khai như profile token, event và recommendation. Các service quản trị, tồn kho, báo cáo, vận chuyển và refund đã được tích hợp dưới dạng bean/use case, chưa có controller quản trị riêng.

Bootstrap trả `csrf_token`; client giữ cookie qua browser hoặc cookie jar và gửi token bằng header `X-CSRF-TOKEN` cho mutation. Dùng token mới sau login/logout. `session_id` công khai trong JSON khác credential cookie. Bật `SESSION_COOKIE_SECURE=true` khi phục vụ qua HTTPS.

Checkout mẫu:

```json
{
  "expected_cart_revision": "1",
  "quote_token": "token-lay-tu-GET-cart",
  "address": {
    "receiver_name": "Demo buyer",
    "phone": "0901000003",
    "street": "Demo street",
    "city": "Ha Noi"
  },
  "payment_method": "COD"
}
```

Sau PUT/DELETE giỏ, gọi GET `/cart` để lấy quote hiện hành. Giá đổi hoặc quote hết hạn sẽ bị từ chối trước khi charge. Retry cùng idempotency key và payload trả receipt gốc; key dùng với payload khác bị từ chối. Request order đang xử lý trả `OPERATION_IN_PROGRESS`, không tạo payment attempt khác.

Payment bị từ chối rõ ràng trả stock/voucher, giữ giỏ. Kết quả gateway không xác định giữ trạng thái PROCESSING/REFUNDING để đối soát; không tự coi là thất bại hoặc charge với key mới. Chưa có quy trình đối soát tự động hay gateway tài chính thật. Mọi order hiện mang `mode=DEMO`; không phát sự kiện purchase live.

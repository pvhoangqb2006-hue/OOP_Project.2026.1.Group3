# Chạy backend và kiểm thử từng tính năng

Yêu cầu **JDK 25**

## Chương trình main tương tác

Main: `src/main/java/group3/presentation/console/BackendConsole.java`.

- Mở file rồi chọn **Run Java** trên hàm `main`.
- Hoặc chọn cấu hình **Backend Console - menu theo vai trò** trong Run and Debug rồi nhấn F5.
- Hoặc dùng terminal PowerShell:

```powershell
.\run-console.ps1
```

Script tự biên dịch và lấy classpath Maven. Những lần sau có thể dùng
`.\run-console.ps1 -SkipBuild` nếu chưa thay đổi code.
Nếu máy chặn chạy script, dùng `powershell -ExecutionPolicy Bypass -File .\run-console.ps1`
cho riêng tiến trình này, hoặc chạy bằng Run Java.

Nếu terminal cũ hiển thị chữ như `KIß╗éM`, hãy dừng lần chạy cũ và mở **Terminal → New Terminal**,
chọn **PowerShell (UTF-8)** rồi chạy lại. Workspace đã cấu hình UTF-8 cho file, terminal và Java;
terminal đang mở trước lúc đổi cấu hình cần được tạo lại. Cấu hình này áp dụng cả nút Run Java và F5.
Khi VS Code báo cấu hình Maven cũ, dùng **Java: Reload Projects**, chọn `backend` và xác nhận.
Không bật chạy tiếp khi build lỗi, vì có thể chạy nhầm các file class chưa được biên dịch đúng.
Source của module `backend` vẫn được đọc từ `backend/pom.xml`.

Chương trình bắt đầu bằng lựa chọn tư cách, rồi yêu cầu **email và mật khẩu**.
Chọn tư cách quản lý không tự cấp quyền: tài khoản phải đúng vai trò và còn hoạt động.

| Tư cách | Email console mẫu | Mật khẩu |
| --- | --- | --- |
| Khách hàng | `customer@demo.local` | `Demo123!` |
| Nhân viên | `staff@demo.local` | `Demo123!` |
| Quản lý | `manager@demo.local` | `Demo123!` |

Tài khoản, sản phẩm và voucher mẫu được tạo riêng khi chạy console. **Không tạo tài khoản mặc định cho server HTTP.**
Console gọi cùng các application service và adapter RAM với backend; không gửi HTTP.
Dữ liệu được giữ khi đăng xuất/đổi vai trò, mất khi tắt chương trình và không chia sẻ với server đang chạy.
Thanh toán và vận chuyển đều mô phỏng.

Các lựa chọn theo tư cách:

| Tư cách | Chức năng |
| --- | --- |
| Chưa đăng nhập | Đăng ký; xem, tìm kiếm, lọc, sắp xếp, phân trang, xem chi tiết/ảnh/biến thể và gợi ý sản phẩm |
| Khách hàng | Cửa hàng; xem/sửa hồ sơ, đổi mật khẩu; xem/thêm/sửa/xóa giỏ; báo giá; đặt hàng COD/thẻ/ví với voucher; xem đơn, thanh toán lại, hủy; gửi yêu cầu hoàn tiền |
| Nhân viên | Cửa hàng và hồ sơ; xem sản phẩm ở mọi trạng thái; đề xuất thêm/sửa/gỡ/đổi giá; thêm/xóa ảnh; thêm/sửa/xóa danh mục; xem kho, đề xuất tồn/nhập hàng; xem đơn, tạo vận đơn, xác nhận giao; tìm/lọc tài khoản |
| Quản lý | Toàn bộ chức năng nhân viên; duyệt/từ chối thay đổi; duyệt/từ chối hoàn tiền; khóa/mở khóa/xóa khách hàng; thêm/sửa/xóa nhân viên; báo cáo; bật/tắt gateway mô phỏng |

Chọn sản phẩm, biến thể, đơn hàng và yêu cầu bằng **số thứ tự**, không phải chép UUID.
Số `0` quay lại hoặc đăng xuất theo tiêu đề menu. Nhập sai số/ngày/tiền sẽ được yêu cầu nhập lại;
lỗi nghiệp vụ hiển thị lý do rồi trở lại menu. EOF kết thúc chương trình.
Ngày báo cáo dùng UTC giống service hiện tại; màn hình ghi rõ UTC.

## Kịch bản kiểm tra phối hợp ba vai trò

1. Đăng nhập khách hàng → Giỏ hàng → thêm SKU và số lượng → Đặt hàng.
   Điền địa chỉ, chọn COD/thẻ/ví; voucher `GIAM20K` hoặc `GIAM10` áp dụng từ 100.000 VND.
   Xem số tiền, trạng thái, tồn kho và giỏ sau mua. Đăng xuất.
2. Đăng nhập nhân viên → Đơn hàng/giao hàng → tạo vận đơn → xác nhận đã giao. Với COD,
   thanh toán chuyển sang đã trả khi giao thành công. Đăng xuất.
3. Đăng nhập khách hàng → Đơn hàng → gửi yêu cầu hoàn tiền cho đơn đã giao. Đăng xuất.
4. Đăng nhập quản lý → Hoàn tiền → duyệt → kiểm tra kho và báo cáo: đơn đã hoàn,
   hàng được trả về kho và tiền được ghi nhận ở mục đã hoàn.
5. Nhân viên đề xuất đổi giá hoặc nhập hàng → quản lý xem yêu cầu chờ và duyệt/từ chối →
   kiểm tra cửa hàng/kho. Yêu cầu dựa trên revision cũ phải báo xung đột nếu dữ liệu đã đổi.
6. Quản lý tắt gateway → khách đặt trả trước: thanh toán thất bại, giỏ và hàng được giữ nguyên.
   Bật lại gateway rồi dùng Thanh toán lại trong thời hạn báo giá 10 phút. Nếu đã hết hạn,
   hủy đơn chờ và đặt đơn mới với báo giá mới.

`ConsoleWorkflowTests` tự động nhập các lựa chọn để kiểm tra luồng bước 1–4 qua chính menu.

## Chạy test riêng và toàn bộ test

```powershell
# Một tính năng
.\mvnw.cmd "-Dtest=AccountRegistrationTests" test
.\mvnw.cmd "-Dtest=CartTests" test
.\mvnw.cmd "-Dtest=ProductApprovalTests" test
.\mvnw.cmd "-Dtest=ConsoleWorkflowTests" test
.\mvnw.cmd "-Dtest=PaymentReconciliationTests" test
.\mvnw.cmd "-Dtest=OpenApiContractTests" test

# Một nhóm tính năng theo package
.\mvnw.cmd "-Dtest=group3.application.account.*Tests" test

# Một phương thức test
.\mvnw.cmd "-Dtest=OrderCheckoutTests#codCheckoutReservesStockAndKeepsPaymentUnpaidUntilDelivery" test

# Toàn bộ test và đóng gói ứng dụng web
.\mvnw.cmd verify
```

VS Code cũng có **Run Test / Debug Test** trên từng class hoặc phương thức.
Kết quả kiểm thử và lỗi chi tiết nằm trong `target/surefire-reports/`.
Mỗi test nghiệp vụ khởi tạo dữ liệu riêng bằng `group3.support.fixture.BackendFixture`, không phụ thuộc thứ tự chạy.
`group3.support.http.HttpTestSupport` chỉ chứa tiện ích HTTP dùng chung, không gộp các bài test tính năng.
Tên class test không đổi nên các lệnh `-Dtest=TenClass` vẫn chạy như trước.

## Cấu trúc thư mục test

```text
src/test/java/group3/
├── application/
│   ├── account/
│   ├── approval/
│   ├── cart/
│   ├── catalog/
│   ├── idempotency/
│   ├── inventory/
│   ├── order/                # Gồm phân trang và đối soát thanh toán
│   ├── profile/              # Hồ sơ ẩn danh và gộp khi đăng nhập
│   ├── promotion/
│   ├── recommendation/       # Phương án dự phòng, ngắt mạch, lưu kết quả
│   ├── refund/
│   ├── report/
│   ├── security/
│   ├── tracking/
│   └── wishlist/
├── domain/promotion/
├── infrastructure/
│   ├── persistence/memory/
│   └── recommendation/       # Gọi thành phần gợi ý qua HTTP thật
├── shared/
│   ├── json/
│   └── money/
├── presentation/
│   ├── console/              # Nhập liệu, đăng nhập và menu
│   └── http/
│       ├── OpenApiContractTests.java
│       ├── account/
│       ├── catalog/
│       ├── commerce/
│       ├── recommendation/
│       ├── security/
│       └── tracking/
├── integration/
│   ├── MainApplicationTests.java
│   ├── console/              # Encoding và luồng phối hợp ba vai trò
│   └── http/                 # Luồng HTTP checkout, giao hàng, hoàn tiền và phân trang đơn
└── support/
    ├── fixture/BackendFixture.java
    └── http/HttpTestSupport.java
```

Các package `application`, `domain`, `infrastructure`, `presentation` và `shared` tương ứng với
nhóm code chính được kiểm thử. Các bài test service có dùng kho RAM và nhiều đối tượng nghiệp vụ;
chúng kiểm tra hành vi của service chứ không được coi là unit test có mock hoàn toàn.
`integration` dành cho khởi tạo Spring và các kịch bản đi qua nhiều nhóm chức năng.

`ConsoleInputTests` nằm cùng package `group3.presentation.console` để kiểm tra `ConsoleInput`
có phạm vi package-private; không cần mở rộng quyền truy cập của code sản phẩm.
Các helper trong `support` được mở quyền truy cập đủ để dùng giữa các package test và không được
đưa vào JAR ứng dụng vì vẫn nằm dưới `src/test`.

| Thư mục trong `group3/` | Các file |
| --- | --- |
| `application/account/` | [AccountRegistrationTests](src/test/java/group3/application/account/AccountRegistrationTests.java), [AccountStatusTests](src/test/java/group3/application/account/AccountStatusTests.java), [ProfileTests](src/test/java/group3/application/account/ProfileTests.java), [StaffManagementTests](src/test/java/group3/application/account/StaffManagementTests.java), [UserSearchTests](src/test/java/group3/application/account/UserSearchTests.java) |
| `application/cart/` | [CartTests](src/test/java/group3/application/cart/CartTests.java), [CartIdempotencyTests](src/test/java/group3/application/cart/CartIdempotencyTests.java), [PriceQuoteTests](src/test/java/group3/application/cart/PriceQuoteTests.java) |
| `application/catalog/` | [CatalogTests](src/test/java/group3/application/catalog/CatalogTests.java), [CatalogQueryTests](src/test/java/group3/application/catalog/CatalogQueryTests.java), [CategoryTests](src/test/java/group3/application/catalog/CategoryTests.java), [ProductImageTests](src/test/java/group3/application/catalog/ProductImageTests.java), [RecommendationTests](src/test/java/group3/application/catalog/RecommendationTests.java) |
| `application/approval/` | [ProductApprovalTests](src/test/java/group3/application/approval/ProductApprovalTests.java) |
| `application/idempotency/` | [IdempotencyExpiryTests](src/test/java/group3/application/idempotency/IdempotencyExpiryTests.java) |
| `application/inventory/` | [InventoryApprovalTests](src/test/java/group3/application/inventory/InventoryApprovalTests.java) |
| `application/order/` | [OrderCheckoutTests](src/test/java/group3/application/order/OrderCheckoutTests.java), [OrderCancellationTests](src/test/java/group3/application/order/OrderCancellationTests.java), [CheckoutIdempotencyTests](src/test/java/group3/application/order/CheckoutIdempotencyTests.java), [PaymentTests](src/test/java/group3/application/order/PaymentTests.java), [ConcurrentPaymentTests](src/test/java/group3/application/order/ConcurrentPaymentTests.java), [UnknownPaymentOutcomeTests](src/test/java/group3/application/order/UnknownPaymentOutcomeTests.java), [PaymentReconciliationTests](src/test/java/group3/application/order/PaymentReconciliationTests.java), [OrderPaginationTests](src/test/java/group3/application/order/OrderPaginationTests.java), [ShippingTests](src/test/java/group3/application/order/ShippingTests.java) |
| `application/profile/` | [AnonymousProfileTests](src/test/java/group3/application/profile/AnonymousProfileTests.java) |
| `application/promotion/` | [VoucherManagementTests](src/test/java/group3/application/promotion/VoucherManagementTests.java) |
| `application/recommendation/` | [RecommendationServiceTests](src/test/java/group3/application/recommendation/RecommendationServiceTests.java) |
| `application/refund/` | [RefundTests](src/test/java/group3/application/refund/RefundTests.java) |
| `application/report/` | [SalesReportTests](src/test/java/group3/application/report/SalesReportTests.java) |
| `application/security/` | [AccessPolicyTests](src/test/java/group3/application/security/AccessPolicyTests.java) |
| `application/tracking/` | [EventTrackingTests](src/test/java/group3/application/tracking/EventTrackingTests.java) |
| `application/wishlist/` | [WishlistTests](src/test/java/group3/application/wishlist/WishlistTests.java) |
| `domain/promotion/` | [VoucherTests](src/test/java/group3/domain/promotion/VoucherTests.java) |
| `infrastructure/persistence/memory/` | [TransactionTests](src/test/java/group3/infrastructure/persistence/memory/TransactionTests.java) |
| `infrastructure/recommendation/` | [HttpRecommendationProviderTests](src/test/java/group3/infrastructure/recommendation/HttpRecommendationProviderTests.java) |
| `shared/` | [MoneyTests](src/test/java/group3/shared/money/MoneyTests.java), [JsonTests](src/test/java/group3/shared/json/JsonTests.java) |
| `presentation/http/` | [OpenApiContractTests](src/test/java/group3/presentation/http/OpenApiContractTests.java) |
| `presentation/http/account/` | [AuthenticationHttpTests](src/test/java/group3/presentation/http/account/AuthenticationHttpTests.java), [ProfileHttpTests](src/test/java/group3/presentation/http/account/ProfileHttpTests.java), [PasswordHttpTests](src/test/java/group3/presentation/http/account/PasswordHttpTests.java) |
| `presentation/http/catalog/` | [CatalogHttpTests](src/test/java/group3/presentation/http/catalog/CatalogHttpTests.java) |
| `presentation/http/commerce/` | [CartHttpTests](src/test/java/group3/presentation/http/commerce/CartHttpTests.java), [AnonymousShoppingHttpTests](src/test/java/group3/presentation/http/commerce/AnonymousShoppingHttpTests.java) |
| `presentation/http/recommendation/` | [RecommendationHttpTests](src/test/java/group3/presentation/http/recommendation/RecommendationHttpTests.java) |
| `presentation/http/security/` | [SessionSecurityHttpTests](src/test/java/group3/presentation/http/security/SessionSecurityHttpTests.java), [AdminAccessHttpTests](src/test/java/group3/presentation/http/security/AdminAccessHttpTests.java) |
| `presentation/http/tracking/` | [EventHttpTests](src/test/java/group3/presentation/http/tracking/EventHttpTests.java) |
| `presentation/console/` | [ConsoleInputTests](src/test/java/group3/presentation/console/ConsoleInputTests.java), [ConsoleLoginTests](src/test/java/group3/presentation/console/ConsoleLoginTests.java), [ConsoleMenuTests](src/test/java/group3/presentation/console/ConsoleMenuTests.java) |
| `integration/` | [MainApplicationTests](src/test/java/group3/integration/MainApplicationTests.java) |
| `integration/http/` | [CheckoutHttpTests](src/test/java/group3/integration/http/CheckoutHttpTests.java), [OrderLifecycleHttpTests](src/test/java/group3/integration/http/OrderLifecycleHttpTests.java) |
| `integration/console/` | [ConsoleWorkflowTests](src/test/java/group3/integration/console/ConsoleWorkflowTests.java), [ConsoleEncodingTests](src/test/java/group3/integration/console/ConsoleEncodingTests.java) |
| `support/fixture/` | [BackendFixture](src/test/java/group3/support/fixture/BackendFixture.java) |
| `support/http/` | [HttpTestSupport](src/test/java/group3/support/http/HttpTestSupport.java) |

Mỗi file `*Tests.java` vẫn chứa các trường hợp của riêng tính năng đó. Các lớp hỗ trợ không có `@Test` và không tự được chạy như một bài test.

## Kiểm tra kết nối với dịch vụ gợi ý Python

`HttpRecommendationProviderTests` dựng HTTP server tạm trong JVM để kiểm tra hợp đồng, thời gian chờ,
phản hồi sai phiên bản hoặc quá lớn. Để thử với tiến trình Python thật (Python 3.9 trở lên, không cần cài gói),
bật seed như trong [README](README.md#chạy-và-kiểm-tra) để có sản phẩm, rồi chạy:

```powershell
python tools/recommendation_stub.py --port 8001
# Terminal khác, trong thư mục backend/
$env:FASHION_RECOMMENDATION_PROVIDER = 'http'
.\mvnw.cmd spring-boot:run
```

Mở `http://localhost:8080/api/v1/recommendations/home`: `model_version` là `1.0.0`, `fallback` là `false`.
Chạy lại stub với `--delay-ms 1500`, `--contract-version 2.0.0`, `--fail` hoặc tắt hẳn stub: danh sách vẫn có
sản phẩm, `model_version` về `rules-1.0`, `fallback` là `true` và `fallback_reason` lần lượt là `TIMEOUT`,
`INCOMPATIBLE_VERSION`, `UNAVAILABLE`, `UNAVAILABLE`. Sau 3 lần lỗi liên tiếp, 30 giây kế tiếp trả `CIRCUIT_OPEN`
mà không gọi stub.

## Cảnh báo và lỗi đã xử lý

- Bổ sung `serialVersionUID`/`@Serial` cho các thực thể dùng snapshot; khai báo các tập hợp nội bộ
  bằng kiểu triển khai có hỗ trợ serialization, vẫn trả collection chỉ đọc ở ranh giới công khai.
- Đặt Javadoc trước annotation của `DemoDataInitializer`; loại import không dùng và thêm `@Override`.
- Đổi API Jackson test đã deprecated từ `asText()` sang `asString()`.
- Chặn số lượng bán không dương, ngăn trừ lượt voucher dưới 0, bảo vệ danh sách dòng đơn.
- Kiểm tra dữ liệu checkout ngay ở service; không để thiếu địa chỉ/phương thức gây NullPointerException.
- Kiểm tra đúng cặp dấu ngoặc kép của revision HTTP; không chấp nhận chuỗi như `1""`.
- Bật `-Xlint:all` trong Maven để phát hiện lại cảnh báo khi biên dịch.

Màu vàng của VS Code còn tùy các extension và thiết lập cá nhân. Đối chiếu thông báo cụ thể
trong **View → Problems**; cảnh báo chính tả trong chú thích tiếng Việt không phải lỗi Java.

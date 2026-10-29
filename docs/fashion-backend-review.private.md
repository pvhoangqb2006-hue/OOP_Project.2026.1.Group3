# Review Fashion Backend — 21/10/2026

> Báo cáo lịch sử cho bản upload trước tích hợp. Code cũ đã được thay bằng implementation trong `backend/src`; đường dẫn và số dòng dưới đây mô tả snapshot lúc review. Xem [trạng thái xử lý hiện tại](../backend/backend-design/09-implementation-status.md) và [hướng dẫn chạy mới](../backend/README.md). Các lệnh build dưới đây là bằng chứng lịch sử, không phải hướng dẫn cho cấu trúc hiện tại.

Phạm vi: toàn bộ 68 file Java, 3.325 dòng trong `backend/fashion-backend/fashion-backend/src`, POM và cấu hình VS Code đi kèm; đối chiếu bộ tài liệu `backend/backend-design/` và module Spring Boot hiện hành. Source không được chỉnh sửa trong lần review này.

**Kết luận kiểm duyệt**

Code mới là prototype ứng dụng desktop JavaFX với dữ liệu RAM. Có phần domain/application dùng lại được, nhưng chưa phải implementation của backend web trong thiết kế. Chưa nên nhập nguyên bộ vào backend chính hoặc cho frontend web gọi trực tiếp các service này. Cần xử lý tính nguyên tử, xác thực chủ thể, vòng đời tài khoản và retry/payment trước; sau đó chuyển phần nghiệp vụ phù hợp sang module Spring Boot.

P1 trong báo cáo là vấn đề cần giải quyết trước khi tích hợp backend web hoặc bật luồng liên quan. P2 là lỗi có điều kiện hoặc quy tắc nghiệp vụ cần sửa/chốt trong phạm vi chức năng. Các vấn đề ở service được kiểm tra trực tiếp trong Java; code mới chưa có HTTP endpoint, vì vậy báo cáo không khẳng định đã chứng minh một đường khai thác qua mạng.

**Kết quả thực thi**

| Kiểm tra | Kết quả | Ý nghĩa |
| --- | --- | --- |
| Maven `test` với POM mới | BUILD SUCCESS, biên dịch 68 source, `No tests to run` | Code biên dịch được; chưa có bằng chứng kiểm thử nghiệp vụ đi kèm |
| Maven `test` tại `backend/` | 1 test `group3.MainApplicationTests` pass | Chỉ kiểm tra ứng dụng Spring Boot cũ; code mới không thuộc module này |
| Harness tạm gọi trực tiếp domain/service | 13/13 tình huống tái hiện được hành vi lỗi/thiếu ràng buộc mô tả dưới đây | Đây là kiểm tra tái hiện vấn đề, không phải 13 acceptance test đã pass |
| Chạy UI JavaFX | Chưa thực hiện | Chưa đánh giá trực quan giao diện hoặc tương tác UI |
| PostgreSQL, HTTP, Python model, tải thực tế | Chưa có implementation để chạy | Chưa thể nghiệm thu các tiêu chí tích hợp/latency trong design |

Lệnh build đã dùng, từ `backend/`:

```powershell
.\mvnw.cmd -f fashion-backend\fashion-backend\pom.xml test -B
.\mvnw.cmd test -B '-Dvaadin.launch-browser=false'
```

Harness tái hiện nằm ngoài repository tại `C:/Users/phvie/AppData/Local/Temp/fashion-backend-review-dcf0a012bd5c430eb75e9abf3788206a/ReviewChecks.java`. Harness dùng fake repository lỗi và gateway có barrier cho tình huống lỗi/concurrency; không kết nối cổng thanh toán thật.

**Các phát hiện cần sửa**

**R01 — P1: Code mới chưa tham gia ứng dụng backend chính.**

Vị trí: `backend/fashion-backend/fashion-backend/pom.xml:15–31`, `src/presentation/Launcher.java:10–11`, `src/presentation/FashionStoreApp.java:40–47`.

POM mới chỉ khai báo JavaFX, target Java 17 và entry point desktop. POM `backend/pom.xml` không khai báo module/dependency đến project mới; source mới nằm ngoài `backend/src/main/java`, package cũng không nằm dưới `group3`. Chạy backend hiện hành vẫn chỉ có controller Hello World. Build/test xanh tại `backend/` không kiểm tra 68 class mới.

Đối chiếu design 01, B01/B09/B15: cần Spring Boot, REST và một source tree chính. Nên chọn các domain/service cần dùng, đưa vào module hiện hành và đăng ký bean rõ ràng; giữ JavaFX như demo riêng nếu nhóm còn cần. Không chỉ copy thư mục rồi coi là đã tích hợp. `<sourceDirectory>src</sourceDirectory>` là cấu hình Maven hợp lệ và đã build thành công; đường dẫn package vật lý khác quy ước không phải lỗi biên dịch đã quan sát.

**R02 — P1: Checkout thay đổi dữ liệu trước khi biết lưu đơn thành công, không rollback.**

Vị trí: `src/domain/Order.java:57–65`, `src/application/OrderService.java:56–65`.

`Order.place()` trừ stock, tăng soldCount, dùng voucher, thêm địa chỉ và xóa giỏ. Sau đó service mới gọi `orders.save()`. Nếu repository thất bại, các thay đổi trước đó vẫn còn. Harness thay repository đơn hàng bằng adapter ném lỗi ở save: kết quả không có đơn nào được lưu, stock từ 10 xuống 8, giỏ từ 2 về 0.

Đối chiếu design 03 phần transaction và 01 phần transaction: cần ranh giới nguyên tử cho đơn/cart/stock/voucher/idempotency. Với database phải dùng transaction và persistence adapter thích hợp; không gọi payment network trong transaction dài. Với prototype RAM cũng cần tính toàn bộ kết quả trước khi commit hoặc cơ chế phục hồi. Chỉ gắn annotation transaction lên object RAM không làm các object đó tự rollback.

**R03 — P1: Hai request thanh toán đồng thời gửi hai lệnh charge cho một order.**

Vị trí: `src/application/OrderService.java:69–85`, `src/application/PaymentGateway.java:8`, `src/domain/Payment.java:19–24`.

Hai lời gọi cùng đọc trạng thái PENDING rồi cùng gọi gateway. `markPaid()` chỉ chạy sau tác động ngoài; phát hiện PAID lúc đó đã muộn. Harness dùng một đơn PENDING sau lần thanh toán lỗi và gateway có barrier để hai request cùng đi qua kiểm tra: quan sát 2 charge, trong khi một luồng báo lỗi hoặc tranh chấp trạng thái.

Cổng hiện tại là giả lập; bằng chứng là số lệnh charge, chưa phải tiền thật bị thu hai lần. Khi nối gateway thật, cần payment attempt/idempotency key ổn định theo order/attempt, transition nguyên tử để claim xử lý, unique constraints và đối soát kết quả. `synchronized` đơn thuần chỉ bảo vệ một JVM và không thay thế chống lặp tại gateway. Đối chiếu design 03/06 và C15 về xử lý payment/purchase một lần.

**R04 — P1: Tài khoản đã xóa có thể được tự ghi trở lại repository.**

Vị trí: `src/application/UserService.java:54–60`, `src/application/CartService.java:18–20`, `src/application/AccountService.java:14–15`.

Xóa user chỉ loại khỏi map; object vẫn ACTIVE và có thể còn là `currentUser`. `addToCart()` nhận object cũ, gọi `users.save(customer)` và đưa chính tài khoản đã xóa trở lại. Harness tái hiện: login → manager xóa customer → customer cũ add cart → user xuất hiện lại → đặt đơn CONFIRMED thành công.

Cần trạng thái vô hiệu hóa/tombstone hoặc quy trình xóa có kiểm soát, thu hồi phiên, xác minh actor vẫn tồn tại và đang được cấp quyền tại biên use case. Tách thao tác insert khỏi update để save không âm thầm tạo lại dữ liệu đã xóa. Đối chiếu thiết kế identity/session và C10/C22.

**R05 — P1 trước tích hợp web: Service tin object actor truyền vào, chưa có ranh giới xác thực.**

Vị trí: `src/application/AccountService.java:31–55`, `src/application/CartService.java:37–39`, `src/application/UserService.java:70–78`, `src/infrastructure/AppContext.java:35–46`.

`currentUser` là một trường mutable trên AccountService, nhưng các service không dùng nó để xác định actor. Chúng nhận `Customer`, `Staff`, `Manager` và thường chỉ kiểm tra `ensureActive()`. Có hai bằng chứng riêng: sau logout vẫn thay đổi giỏ bằng customer cũ; một `new Manager(...)` chưa tồn tại trong repository vẫn gọi addStaff thành công.

Trong desktop một người dùng, truyền object có thể là giả định nội bộ. Với backend web trong design, caller không được tự quyết định actor. Cần lấy identity từ session/security context đã xác thực, kiểm tra quyền và owner; không giữ người dùng hiện hành trong singleton. `checkOwner()` hiện có ích nhưng chỉ đúng khi customer đầu vào đã đáng tin. Đối chiếu design 02 phần SOLID, 04 session và 07 security. Chưa có HTTP route mới nên chưa chứng minh truy cập trái phép từ browser.

**R06 — P1: Checkout tự chấp nhận giá đã tăng, thiếu xác nhận lại theo quote.**

Vị trí: `src/domain/CartItem.java:19–20`, `src/domain/Order.java:50–56`, `src/application/OrderService.java:56–59`.

Giỏ luôn đọc giá hiện tại từ Product. Server tính lại giá là đúng, nhưng không có expected revision/quote để biết người dùng đã xác nhận giá nào. Harness: khách xem subtotal 100.000; manager duyệt tăng lên 200.000; đặt đơn vẫn thành công với subtotal 200.000. Với phương thức online, service còn tự gọi charge số tiền mới.

Đối chiếu rõ với design 04 phần quote và C23: phải trả PRICE_CHANGED để khách xác nhận lại. Cần quote ràng buộc owner/cart/revision/giá/hạn dùng và kiểm tra trước khi tạo đơn/charge.

**R07 — P2: Payment thất bại vẫn tiêu stock/voucher, xóa giỏ và tăng số đã bán; chưa có vòng đời giữ chỗ.**

Vị trí: `src/domain/Order.java:57–65`, `src/application/OrderService.java:65`, `src/application/OrderService.java:75–81`.

Tắt gateway rồi đặt 2 món với voucher: service trả order PENDING/payment FAILED, stock 10 → 8, giỏ về 0, soldCount lên 2, voucher còn ít hơn một lượt. Đơn có thể retry/hủy thủ công, nhưng chưa có expiry/release tự động; kết quả boolean của processPayment bị placeOrder bỏ qua.

Giữ đơn chờ thanh toán có thể là lựa chọn nghiệp vụ. Khi chọn cách đó cần reservation có hạn, release khi hết hạn/thất bại cuối cùng và tách reserved/sold. Nếu demo coi lỗi payment là hủy checkout, cần hoàn tác các thay đổi phù hợp. Design 06 xác định LIVE stock/reservation chưa nằm trong v0.1; cần chốt chính sách trước khi xem luồng này là hoàn chỉnh.

**R08 — P2: Duyệt yêu cầu tồn kho cũ ghi đè biến động bán hàng mới.**

Vị trí: `src/domain/StockChangeRequest.java:24–26,66–69`, `src/application/ApprovalService.java:37–41`.

Yêu cầu lưu một số tồn tuyệt đối nhưng không lưu expected revision. Harness: tạo yêu cầu stock=10 → bán 2, còn 8 → duyệt yêu cầu cũ, stock trở lại 10. Cần revision tại thời điểm kiểm kê/yêu cầu và từ chối yêu cầu đã stale, hoặc dùng điều chỉnh delta với ngữ nghĩa nghiệp vụ rõ. Price/product change request cũng cần chính sách khi nhiều yêu cầu chồng lên nhau.

**R09 — P2: Domain cho xác nhận đơn online chưa thanh toán.**

Vị trí: `src/domain/Order.java:69–70`; kiểm tra payment chỉ có trong một nhánh `src/application/OrderService.java:117–121`.

Sau payment lỗi, gọi public `order.confirm()` chuyển đơn sang CONFIRMED trong khi payment FAILED. State machine chỉ kiểm tra chuyển trạng thái, chưa giữ bất biến giữa order và payment. Cần guard tại hành vi domain phù hợp hoặc command riêng `confirmDemo`/`confirmVerifiedPayment`; mọi đường gọi phải tuân cùng quy tắc. Đây là lỗi domain được tái hiện trực tiếp, chưa phải endpoint cho phép người dùng tự đánh dấu PAID.

**R10 — P2: Đơn đã hủy vẫn tạo tín hiệu “mua cùng nhau”.**

Vị trí: `src/application/CatalogService.java:85–95`.

`viewRelatedProducts()` duyệt mọi order, không lọc trạng thái/payment. Harness tạo một đơn duy nhất chứa A và B khác thương hiệu, hủy đơn, rồi query A: B vẫn được trả nhờ bought-together. Cùng đường code có thể đọc đơn payment thất bại. Cần chọn tập giao dịch hợp lệ theo chính sách và tách nguồn demo/live. Nếu giữ thuật toán này, nên coi là heuristic demo/fallback, không coi là Hybrid service đã hoàn thành theo design 05.

**R11 — P2: Money có thể overflow thành số dương nhỏ mà không báo lỗi.**

Vị trí: `src/shared/Money.java:19–32`.

Harness: `Money.of(4611686018427387905L).times(4)` trả amount=4. Kiểm tra số âm ở constructor không phát hiện được mọi overflow. Cần phép toán có kiểm tra overflow và giới hạn đầu vào; nếu hỗ trợ tiền lẻ/currency theo contract thì bổ sung representation và quy tắc làm tròn phù hợp. Dùng long đơn vị VND không tự động là sai; vấn đề đã chứng minh là overflow, còn currency/decimal là khoảng cách với design 02/04.

**R12 — P2: Update nhân viên thất bại nhưng một phần hồ sơ đã đổi.**

Vị trí: `src/application/UserService.java:82–86`, `src/infrastructure/InMemoryRepository.java:18–25`.

`updateProfile()` thay tên/số điện thoại trước khi `changePosition()` validate. Harness gửi tên mới hợp lệ nhưng position rỗng: method ném ValidationException, song tên trong repository đã đổi vì map giữ cùng object reference. Validate toàn bộ input trước mutation hoặc tạo kết quả mới rồi commit nguyên tử. Không thể dựa vào việc chưa gọi save để kết luận dữ liệu RAM chưa thay đổi.

**R13 — P2: Báo cáo bestseller gộp các sản phẩm khác ID nhưng trùng tên.**

Vị trí: `src/application/ReportService.java:53–67`, `src/application/SalesReport.java:10–12`.

Map thống kê dùng productName làm khóa. Harness tạo hai sản phẩm khác ID/thương hiệu, cùng tên Product A, mỗi loại bán 2: báo cáo chỉ có `{Product A=4}`. Nên group theo product/article ID và giữ tên làm thuộc tính hiển thị. Ngoài lỗi này, nhóm cần chốt revenue là doanh số đơn xác nhận hay tiền đã thu: hiện CONFIRMED/SHIPPING/DELIVERED đều được cộng, kể cả COD chưa thu; refundedAmount lọc theo ngày tạo đơn, chưa có ngày hoàn tiền.

**Đối chiếu toàn bộ nhóm thiết kế**

| Thiết kế | Phần phù hợp | Khoảng cách còn lại |
| --- | --- | --- |
| 01 — Architecture | Tách domain/application/infrastructure; gateway là interface | Runtime JavaFX và RAM; chưa có REST, PostgreSQL, model HTTP; AppContext wiring thủ công cho desktop |
| 02 — Domain/OOP | Hành vi trong Cart/Order/Product; record Address/Money; constructor injection | Bất biến payment chưa giữ ở domain; actor do caller truyền; thiếu profile/session/token; Money chưa có currency; domain User gọi trực tiếp Passwords |
| 03 — Database | Có phân biệt Product/ProductVariant; OrderItem chụp tên/giá tại thời điểm đặt | Chưa có DDL/migration/persistence; ID sinh theo sequence JVM; thiếu ID nhập/rehydrate, article ID gốc, currency, UNKNOWN availability, mode/source, revisions và idempotency |
| 04 — Frontend API | Một số hành vi tương ứng catalog/cart/order có sẵn trong service | Không có controller/DTO/error mapper/cookie/CSRF; thiếu pagination, quote/ETag/key; quantity tối đa 10 trong code, 99 là tham số thiết kế đang đề xuất |
| 05 — Model contract | Có related/similar heuristic có thể dùng tham khảo | Không có RecommendationGateway/provider/stub đúng contract, HTTP adapter, schema/version validation, timeout, fallback release, delivery/attribution |
| 06 — Realtime | Có thao tác cart/order nền tảng | Chưa có event store, projection, profile token, anonymous session/login merge, read-after-event, purchase event/dedup |
| 07 — Acceptance | Source biên dịch thành công | Không có test của code mới; C23 đã tái hiện vi phạm ở service; C13/C15/C03–C07 chưa đủ cơ chế triển khai để nghiệm thu |
| 08 — Decisions | Có port thay thế cho tác động ngoài | B01/B03/B04/B09/B10/B15 chưa được hiện thực theo thiết kế; v0.1 lại đang đầu tư nhiều vào voucher/shipping/refund/admin ngoài lát cắt đầu |

Đây là đối chiếu mức độ hiện thực, không phải kết luận mọi mục chưa triển khai đều là bug. Các tham số đề xuất như quantity 99 có thể được nhóm đổi có kiểm soát. Việc code dùng `com.project.fashion` là khác quy ước package đã thống nhất, không phải nguyên nhân của các lỗi nghiệp vụ.

**Đánh giá OOP và phần nên giữ**

- Cart kiểm tra số lượng và stock; OrderStatus mô tả các chuyển trạng thái rõ ràng. Nên giữ và bổ sung các bất biến còn thiếu.
- OrderItem lưu snapshot tên/giá; tránh đơn cũ bị tính lại theo giá sản phẩm mới. Address và Money là record, phù hợp cho giá trị bất biến.
- Voucher/FixedVoucher/PercentVoucher thể hiện đa hình có ý nghĩa; ChangeRequest dùng quy trình approve/reject chung với hành vi áp dụng riêng.
- PaymentGateway, ShippingProvider và Repository tách phần điều phối khỏi adapter; constructor injection giúp harness thay dependency để kiểm tra lỗi.
- Domain không import Spring/JPA/JavaFX. Tuy nhiên User phụ thuộc Passwords/thuật toán credential cụ thể; nếu giữ ranh giới identity adapter như design, nên chuyển trách nhiệm này về thành phần xác thực.
- Collection trả về unmodifiable giúp ngăn sửa danh sách từ ngoài, nhưng các phần tử vẫn là object mutable. Không dùng chúng trực tiếp làm HTTP DTO và không coi unmodifiable là snapshot/transaction isolation.
- Passwords dùng salt ngẫu nhiên, PBKDF2 và constant-time comparison cho kết quả hash. Work factor cố định 10.000, format không chứa thuật toán/iteration version; cần đánh giá chi phí và đường nâng cấp trước triển khai web. Không có benchmark password security trong lần review này.
- BaseEntity AtomicLong phù hợp demo một JVM; không đáp ứng ID ổn định qua restart/nhiều instance hay giữ nguyên H&M article ID. Cần thiết kế identity trước persistence/inference mapping.
- JavaFX hiện chỉ tự login manager demo và hiển thị ba bảng snapshot. Code chưa cung cấp UI đăng nhập/thao tác mua hàng/duyệt cho các service; không xem số method trong service là số luồng đã được demo end-to-end.

**Thứ tự xử lý đề xuất cho nhóm**

1. Lead chốt đây là prototype nghiệp vụ để tham khảo; chọn một module Spring Boot chính và thống nhất các tên/ID/contract. Duy trì một nguồn source chính, không thêm tầng thư mục trùng tên fashion-backend.
2. Hai backend developer xử lý R02–R06 và đưa các kịch bản tái hiện thành regression tests. Tách identity xác thực khỏi object được caller chọn; tách giao dịch nội bộ khỏi tác động payment bên ngoài.
3. Người database cùng backend chốt article/SKU ID, migrations, constraints, optimistic locking, cart/order snapshot và transaction. Adapter RAM không được coi là bằng chứng hành vi PostgreSQL.
4. Hoàn thành lát cắt catalog → anonymous session → event → profile → stub recommendation → frontend, theo thứ tự trong design 07. Người frontend dùng API/fixture thống nhất thay vì phụ thuộc class JavaFX.
5. Chỉ mở rộng payment/shipping/voucher/refund/admin sau khi chốt phạm vi. Nếu giữ làm demo, ghi rõ mode/source, giả lập và tiêu chí nghiệm thu riêng.

Chưa thay đổi source, chưa refactor hay tích hợp module mới trong lần review này. Báo cáo này là tài liệu bổ sung duy nhất trong repository; build tạo các thư mục target được Git bỏ qua.

# Rà soát tổng thể backend — 27/10/2026

> Báo cáo lịch sử của snapshot 27/10. Source đã được tổ chức lại ngày 29/10: xem [bản đồ package mới](../backend/backend-design/10-package-structure.md) và [trạng thái hiện tại](../backend/backend-design/09-implementation-status.md). Lỗi thiếu entry point nêu dưới đây đã được xử lý bằng `FashionStoreApplication`; 22/22 test và đóng gói JAR đã pass. Đường dẫn/số lượng file trong phần còn lại mô tả bản trước refactor.

## 1. Kết luận và phạm vi kiểm chứng

Backend hiện là **một module Maven Java 25, Spring Boot 4.1.1, tổ chức theo tầng**, với domain OOP và các port/adapter. Nghiệp vụ thương mại đã chuyển vào `backend/src`; không còn cây JavaFX riêng. Persistence hiện chỉ là RAM trong profile `demo`; thanh toán và vận chuyển đều giả lập. PostgreSQL, behavior/profile và tích hợp recommendation theo thiết kế chưa được triển khai trong backend này.

**Snapshot hiện tại chưa chạy được bộ kiểm thử Spring/HTTP:** `backend/src/main/java/group3/MainApplication.java` đang bị xóa trong working tree, không có lớp thay thế chứa `@SpringBootApplication`/`@SpringBootConfiguration`. Vì vậy không thể kết luận các HTTP API đang hoạt động chỉ từ README.

Phạm vi rà soát: 79 file Java production, 4 file Java test, POM, cấu hình resources/wrapper, README backend và tài liệu thiết kế 01–09; đối chiếu README tổng, `docs/README.md`, báo cáo cũ và README database. Đánh giá working tree hiện tại, bao gồm các file modified/untracked; không chỉ đánh giá HEAD. Không sửa source nghiệp vụ trong lần rà soát này.

### Kết quả chạy thực tế

Lệnh từ `backend/`, dùng JDK 25.0.1:

```powershell
.\mvnw.cmd clean verify -B
```

| Kiểm tra | Kết quả ngày 27/10 |
| --- | --- |
| Biên dịch production | Thành công: 79 source files |
| Biên dịch test | Thành công: 4 source files |
| `CommerceRegressionTests` | **18/18 pass** |
| `HttpIntegrationTests` | Lỗi bootstrap: không tìm thấy `@SpringBootConfiguration`; 3 test method HTTP chưa thực thi được |
| `MainApplicationTests` | Lỗi bootstrap cùng nguyên nhân; test context chưa thực thi được |
| Toàn bộ `clean verify` | **BUILD FAILURE**, dừng ở pha test, chưa hoàn tất đóng gói/verify |

Surefire tổng hợp `Tests run: 20, Failures: 0, Errors: 2`. Hai errors là lỗi khởi tạo hai test class; **không được đọc thành 20 test nghiệp vụ đã chạy**. Source khai báo 22 method `@Test`: 18 regression + 3 HTTP + 1 context. Bằng chứng máy sinh nằm tại `backend/target/surefire-reports/`; `target/` là output tạm, bị thay khi build tiếp.

### Đối chiếu kết quả lần trước

- [docs/README.md](README.md) là mục lục tài liệu; kết quả review cũ thực sự nằm ở [fashion-backend-review.md](fashion-backend-review.md), ngày 21/10.
- Bản 21/10 kiểm tra prototype JavaFX: 68 file, chưa có REST và chưa có test nghiệp vụ của source mới. Những con số đó không mô tả bản hiện tại.
- [09-implementation-status.md](../backend/backend-design/09-implementation-status.md), ngày 22/10, ghi nhận chuyển sang Spring Boot và các sửa lỗi. Rà soát 27/10 xác nhận nhiều sửa đổi qua 18 regression test, nhưng phát hiện mất entry point, khiến nhận định Spring context/HTTP đã được kiểm tra trong tài liệu trước không còn đủ để khẳng định snapshot này chạy được.

## 2. Cấu trúc thư mục hiện tại

```text
backend/
├── .mvn/wrapper/maven-wrapper.properties  # Maven distribution cho wrapper
├── .gitattributes, .gitignore             # Quy ước Git/output bị bỏ qua
├── mvnw, mvnw.cmd                        # Chạy Maven trên Unix/Windows
├── pom.xml                              # Java 25; Spring Web MVC, Security, Test
├── README.md                            # Hướng dẫn, API và giới hạn demo
├── backend-design/
│   ├── README.md
│   ├── 01-architecture.md
│   ├── 02-domain-and-oop.md
│   ├── 03-database.md
│   ├── 04-frontend-api.md
│   ├── 05-model-service-contract.md
│   ├── 06-realtime-and-consistency.md
│   ├── 07-engineering-and-acceptance.md
│   ├── 08-decisions.md
│   └── 09-implementation-status.md
├── src/main/
│   ├── java/group3/
│   │   ├── config/          # 3 file: wiring, Security, seed opt-in
│   │   ├── controller/      # 5 file: 3 REST controllers, filter, mapper lỗi
│   │   ├── dto/             # 1 file ApiViews, chứa nhiều nested record DTO
│   │   ├── service/         # 18 file: use case, policy, port, report value
│   │   ├── model/           # 34 file: entity, value, enum, state machine
│   │   ├── repository/      # 1 interface Repository<T>
│   │   ├── infrastructure/  # 6 adapter RAM/Spring/payment/shipping
│   │   └── shared/          # 11 file: Money, Guard, lỗi, text/fingerprint
│   └── resources/application.properties
├── src/test/java/group3/
│   ├── BackendFixture.java
│   ├── CommerceRegressionTests.java
│   ├── HttpIntegrationTests.java
│   └── MainApplicationTests.java
└── target/                              # Maven output, không phải source
```

`MainApplication.java` **không có trong cây source hiện tại**, dù Git vẫn theo dõi phiên bản trước của file và ghi nhận nó bị xóa. `backend-design/` là tài liệu, không phải module runtime. `database/`, `frontend/`, `docs/` nằm ngoài module Maven backend; không có SQL/migration được thực thi chỉ vì đã có tài liệu thiết kế database.

### Vai trò và sự liên kết giữa các package

| Package | Nội dung cụ thể | Liên kết chính |
| --- | --- | --- |
| `config` | `BackendConfiguration`, `SecurityConfiguration`, `DemoDataInitializer` | Tạo bean, inject repository/port vào service, cấu hình session/CSRF; seed chỉ bật chủ động ở demo |
| `controller` | `AccountController`, `CatalogController`, `CommerceController`, `ApiErrors`, `RequestContextFilter` | Nhận HTTP, lấy input/header, gọi service, trả DTO hoặc Problem Details |
| `dto` | `ApiViews.UserView`, `ArticleCard`, `ArticleDetail`, `CartView`, `OrderView`… | Chuyển dữ liệu model thành response; không trả password hash |
| `service` | Account, User, Catalog, Cart, Order, ProductManagement, Inventory, Approval, Refund, Report; AccessPolicy, IdempotencyService; 5 port | Điều phối use case, kiểm tra actor/quyền, transaction, persistence và tích hợp ngoài |
| `model` | User/Customer/Staff/Manager; Product/SKU/Category; Cart; Order/Payment; Voucher; ChangeRequest; RefundRequest; Quote/Receipt | Giữ trạng thái và luật nghiệp vụ; phụ thuộc `shared` và Java standard library |
| `repository` | `Repository<T extends BaseEntity>` | Hợp đồng insert/update/query/delete; tách `insert` khỏi `save` |
| `infrastructure` | `InMemoryRepository`, `InMemoryUnitOfWork`, `SpringIdentity`, `SpringCredentialHasher`, hai simulated gateway | Hiện thực các interface bằng công nghệ cụ thể |
| `shared` | `Money`, `Guard`, `Fingerprint`, `TextUtil`, hệ exception | Giá trị và quy tắc dùng chung; không chứa service điều phối toàn hệ thống |

Sơ đồ dưới biểu diễn **phụ thuộc mã nguồn**. Mũi tên nét đứt `implements` đi từ adapter tới hợp đồng mà nó hiện thực; lúc chạy, lời gọi qua interface được chuyển tới adapter do `config` inject.

```mermaid
flowchart TB
    FE[Frontend / HTTP client] --> SEC[Security filter chain + RequestContextFilter]
    SEC --> C[controller: Account / Catalog / Commerce]
    C --> S[service: use cases + AccessPolicy + Idempotency]
    C --> DTO[dto: ApiViews]
    DTO --> M[model: entity / value / state machine]
    S --> M
    S --> R[repository: Repository interface]
    S --> P[service ports: UnitOfWork / Identity / Hasher / Payment / Shipping]
    IR[infrastructure: InMemoryRepository] -. implements .-> R
    IA[infrastructure: InMemoryUnitOfWork / Spring adapters / Simulated gateways] -. implements .-> P
    IR --> RAM[(RAM state)]
    IA --> RAM
    CFG[config: bean wiring + security + optional seed] -. injects .-> S
    CFG -. creates .-> IR
    CFG -. creates or configures .-> IA
    S --> SH[shared: Money / Guard / exceptions]
    M --> SH
    D[backend-design + docs] -. describes .-> S
    T[src/test: fixture + regression + HTTP/context tests] -. verifies .-> S
    T -. verifies .-> C
```

`SpringIdentity` đọc `SecurityContextHolder`; `SpringCredentialHasher` dùng Spring `PasswordEncoder`. Chúng không lưu dữ liệu vào RAM state như repository. RAM chỉ là storage nghiệp vụ và một số map chống lặp của gateway giả lập.

Kiến trúc mục tiêu là modular monolith. **Code hiện tổ chức theo tầng kỹ thuật**, chưa tách thành các module/package `identity`, `behavior`, `recommendation` độc lập như bảng trách nhiệm trong design. Đây là một ứng dụng, không phải microservices; cũng chưa có cơ chế kiểm thử ranh giới module tự động.

## 3. Flow của backend

Các flow HTTP dưới đây được xác định từ source; việc chạy HTTP trên snapshot đang bị chặn bởi lỗi entry point ở mục 1.

### 3.1. Request thông thường và xác thực

1. `RequestContextFilter` gắn `request_id`, header `X-Request-Id`, kiểm tra thời hạn tuyệt đối phiên 24 giờ. Properties đặt idle timeout 30 phút.
2. Spring Security kiểm tra cookie session, CSRF cho mutation và route public/protected. `POST /session` được miễn CSRF nhưng tự kiểm tra Origin nếu browser gửi header này.
3. Controller parse JSON/header rồi gọi service. JSON dùng `snake_case`, unknown fields bị từ chối.
4. Với use case cần quyền, `AccessPolicy` lấy ID qua `CurrentIdentity`, đọc lại user trong repository, kiểm tra active và loại Customer/Staff/Manager. Việc kiểm tra này bổ sung cho filter security.
5. Service chạy thao tác trong `UnitOfWork`, gọi hành vi domain và repository.
6. Controller map kết quả sang DTO. `ApiErrors` map lỗi thành HTTP Problem Details, kèm code/request ID.

Đăng ký đi qua `AccountService` và `CredentialHasher`. Đăng nhập thực tế đi qua `AuthenticationManager`/`DaoAuthenticationProvider` trong `AccountController`; không có method login trong `AccountService`. Login đổi session ID và CSRF, lưu SecurityContext vào session. Logout vô hiệu session cũ rồi tạo session anonymous mới. Anonymous session hiện **chưa có behavior profile hoặc cart anonymous**.

### 3.2. Catalog → cart → quote → order

```mermaid
sequenceDiagram
    participant U as Client
    participant C as Controller + Security
    participant S as Catalog / Cart / Order service
    participant T as UnitOfWork + RAM repository
    participant D as Domain objects
    participant G as SimulatedPaymentGateway
    U->>C: GET catalog/articles và article detail
    C->>S: page / viewProductDetails
    S->>T: Read snapshot, ACTIVE products
    C-->>U: Article DTO + SKU IDs
    U->>C: PUT cart/items/sku + If-Match + Idempotency-Key + CSRF
    C->>S: setQuantity
    S->>T: Resolve actor, replay receipt hoặc check revision
    S->>D: Validate SKU/quantity/stock, update cart
    S->>T: Commit cart + receipt
    C-->>U: Cart DTO + ETag
    U->>C: GET cart
    C->>S: quotedCart
    S->>T: Store quote owner + revision + prices + expiry 10 phút
    C-->>U: Cart + quote_token
    U->>C: POST orders + quote + expected revision + key + CSRF
    C->>S: placeOrder
    S->>T: Check owner, key, quote; create order
    alt COD
        S->>D: Reserve stock/voucher, confirm, complete cart purchase
        S->>T: Commit order + receipt
    else CARD hoặc E_WALLET
        S->>T: Commit pending order + initial receipt
        S->>T: Claim PROCESSING + reserve stock/voucher, commit
        S->>G: Charge bằng key order/attempt, ngoài transaction
        alt Thành công
            S->>T: Mark PAID, confirm, complete cart purchase, commit
        else Decline chắc chắn
            S->>T: Mark FAILED, trả stock/voucher, giữ giỏ, commit
        else Kết quả không xác định
            Note over S,T: Giữ PROCESSING để đối soát; chưa có worker tự động
        end
        S->>T: Nếu xử lý trả về bình thường, lưu final receipt
    end
    C-->>U: Order DTO hoặc lỗi phù hợp
```

- Cart mutation retry trả snapshot receipt gốc trước khi kiểm tra revision hiện tại; key cũ với payload khác bị conflict.
- Quote kiểm tra owner, cart revision, giá và expiry trước checkout; không chấp nhận âm thầm giá mới.
- Order chụp tên/đơn giá vào `OrderItem`; tổng tiền do server tính. Phí giao demo là 30.000 VND, miễn từ subtotal 500.000 VND.
- COD confirm khi tạo đơn, còn payment UNPAID cho tới giao thành công. Online chỉ confirm sau PAID. Tất cả order trả `mode=DEMO`.
- Service có `processPayment()` để retry, nhưng controller **chưa có endpoint retry payment**. Cũng chưa có callback/webhook được xác minh hoặc tác vụ đối soát.

### 3.3. Quản trị, kho, giao hàng và refund

```mermaid
flowchart LR
    ST[Staff hoặc Manager] --> PM[ProductManagementService / InventoryService]
    PM --> CR[Product / Price / Stock ChangeRequest: PENDING]
    MG[Manager] --> AP[ApprovalService]
    AP --> CR
    CR --> RV[Check expected product hoặc SKU revision]
    RV --> APPLY[apply: activate / edit / remove / change price / stock]
    APPLY --> COMMIT[UnitOfWork commit products + request]
    OS[OrderService: createShipment] --> SP[ShippingProvider giả lập]
    SP --> SHIP[Order SHIPPING]
    SHIP --> DEL[Staff: DELIVERED, COD mark PAID]
    DEL --> RF[Customer: RefundService.requestRefund]
    RF --> RA[Manager: approve / reject]
    RA --> GW[PaymentGateway refund nếu online]
    GW --> RET[REFUNDED + trả tồn kho và giảm soldCount]
```

Các luồng quản trị này mới được gọi ở mức service/test, **chưa có HTTP controller tương ứng**. Thêm/sửa/gỡ sản phẩm, giá và kho đi qua request duyệt; thao tác category và URL ảnh hiện cập nhật trực tiếp bởi staff, không qua request duyệt.

State machine order trong source:

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> CONFIRMED: COD hoặc online PAID + reservation hợp lệ
    PENDING --> CANCELLED: Hủy hợp lệ
    CONFIRMED --> SHIPPING: Tạo shipment
    CONFIRMED --> CANCELLED: Hủy, refund trước nếu đã trả tiền
    SHIPPING --> DELIVERED: Staff xác nhận giao
    DELIVERED --> REFUNDED: Manager duyệt refund
```

### 3.4. Transaction RAM đang làm gì?

`InMemoryUnitOfWork` dùng một `ReentrantLock` chung và `ThreadLocal` scope. Mỗi transaction tạo bản sao toàn bộ object graph bằng Java serialization; write thành công mới thay committed state bằng bản sao mới. Exception bỏ working snapshot. Object trả ra không sửa trực tiếp state đã commit.

Cách này giải quyết rollback và concurrent mutation **trong một JVM**, có test tương ứng. Nó chưa cung cấp dữ liệu bền, transaction giữa nhiều instance hay transaction chung với gateway. Payment/shipping được gọi ngoài transaction; vì vậy trạng thái không xác định cần đối soát riêng.

## 4. Thống kê chức năng

### Quy tắc đếm

Đếm **25 nhóm chức năng** dưới đây theo nghiệp vụ và các hợp đồng hiện có; đây là cách gom nhóm cho báo cáo, không phải số use-case chính thức trong Astah, số endpoint hoặc phần trăm tiến độ.

| Mức triển khai | Số nhóm | Cách hiểu |
| --- | ---: | --- |
| A — Đủ đường code cho phạm vi API demo đã giới hạn | **8** | Có controller/service/domain cần thiết cho phạm vi ghi trong bảng; chưa thể nghiệm thu HTTP ở snapshot này vì lỗi khởi động |
| B — Đã làm một phần | **11** | Có service/domain nhưng thiếu API, tích hợp hoặc vòng đời đầy đủ |
| C — Chưa triển khai | **6** | Chưa có implementation backend cho nhóm chức năng theo design |
| Tổng | **25** | 8 + 11 + 6 |

**Nếu “hoàn thiện” nghĩa là chạy và nghiệm thu end-to-end trên bản hiện tại: chưa thể xác nhận nhóm API nào hoàn thiện.** Có 8 nhóm đã đủ đường code demo, nhưng toàn bộ ứng dụng vẫn bị chặn ở bootstrap. Nếu nghĩa là sẵn sàng production theo toàn bộ design, chưa có cơ sở công nhận backend hoàn tất. Không quy 8/25 thành tỷ lệ hoàn thành vì các nhóm khác nhau rất nhiều về khối lượng.

### A. Tám nhóm đã có đủ đường code API demo

| # | Nhóm | Bằng chứng và giới hạn |
| ---: | --- | --- |
| 1 | Đăng ký customer | `POST /auth/register` → `AccountService.register`; normalize email, hash credential, chống trùng trong RAM |
| 2 | Bootstrap session, login/logout, CSRF | `AccountController` + `SecurityConfiguration`; rotate session ID/CSRF, cookie session, chặn đổi account khi chưa logout |
| 3 | Xem/sửa hồ sơ bản thân | `GET/PATCH /users/me`; actor từ security context, DTO không chứa credential |
| 4 | Catalog cơ bản | List/detail sản phẩm ACTIVE, biến thể SKU, cursor/limit/category; chưa bao gồm search nâng cao hoặc catalog H&M thiếu giá/stock |
| 5 | Giỏ hàng customer | GET, PUT quantity tuyệt đối 1..99, DELETE, If-Match/revision, idempotency; chưa có giỏ anonymous hoặc behavior event |
| 6 | Quote và bảo vệ giá checkout | Quote 10 phút, owner/revision/prices/expiry; regression test cho hết hạn, foreign quote và đổi giá |
| 7 | Tạo đơn demo | COD và online giả lập; snapshot giá, tính phí/voucher, rollback, payment claim và chống charge lặp có regression tests |
| 8 | Xem và hủy đơn của chính mình | GET list/detail, ownership check, cancel theo trạng thái; list hiện không có cursor/limit; không gồm dashboard xử lý đơn của staff |

Các nhóm A có giới hạn đã nêu, không có nghĩa toàn bộ contract 04 đã hoàn tất. `HttpIntegrationTests` chứa ba kịch bản auth/CSRF/checkout/ownership/logout/input identity nhưng hiện chưa chạy qua bootstrap.

### B. Mười một nhóm chưa hoàn thiện

| # | Nhóm | Phần đã có | Phần còn thiếu |
| ---: | --- | --- | --- |
| 9 | Đổi mật khẩu | `AccountService.changePassword`, kiểm tra mật khẩu cũ | Endpoint/DTO và kiểm thử HTTP; quy trình thu hồi phiên khi đổi credential cần được chốt |
| 10 | Tìm kiếm, lọc, sắp xếp catalog nâng cao | `CatalogService.searchProducts/filterProducts/sortProducts`, `ProductFilter`, `ProductSort` | Controller hiện chỉ nhận category/cursor/limit; chưa expose keyword/price/brand/size/color/sort |
| 11 | Quản lý user và nhân viên | `UserService`: tìm/lọc, lock/unlock, soft delete, staff add/update/remove | API quản trị, DTO, pagination và kiểm thử đầy đủ theo role |
| 12 | Quản lý sản phẩm, category và ảnh | `ProductManagementService`, URL ảnh, category CRUD, request thêm/sửa/gỡ | API quản trị; chưa có upload/media storage; không nhầm URL ảnh với upload ảnh |
| 13 | Duyệt thay đổi sản phẩm/giá/kho | `ApprovalService`, ba subclass ChangeRequest, kiểm tra stale revision | Endpoint danh sách/approve/reject, DTO và kiểm thử HTTP workflow |
| 14 | Quản lý tồn/nhập hàng | `InventoryService`, request cập nhật tồn hoặc nhập thêm có supplier text | API và quy trình nhập kho thực; reservation TTL/đối soát tồn cho LIVE |
| 15 | Xử lý/giao đơn của staff | `viewAllOrders`, `createShipment`, `updateOrderStatus(DELIVERED)`, simulated shipping | API staff, carrier thật, webhook/tracking và phục hồi khi tác động ngoài chưa rõ |
| 16 | Yêu cầu và duyệt refund | `RefundService`, gateway giả lập, trả tồn kho; test refund áp một lần | API customer/manager, thanh toán thật, đối soát và kiểm thử failure/concurrency mở rộng |
| 17 | Voucher/khuyến mãi | `Voucher`, `FixedVoucher`, `PercentVoucher`; checkout nhận code | Chưa có service/controller quản lý/vòng đời voucher; demo seed hiện không tạo voucher |
| 18 | Báo cáo doanh số | `ReportService`, doanh thu đơn PAID, refund, top 5 theo article ID, tồn thấp | API/DTO report, test rộng hơn; hiện lọc theo ngày tạo đơn UTC, chưa có paidAt/refundedAt để báo cáo theo ngày giao dịch |
| 19 | Sản phẩm liên quan/tương tự heuristic demo | `viewRelatedProducts` dựa DELIVERED+PAID và cùng brand; similar theo category/khoảng giá | Endpoint và kiểm thử đầy đủ; đây chưa phải Python Hybrid/personalization theo design 05 |

### C. Sáu nhóm chưa triển khai trong backend

| # | Nhóm | Bằng chứng khoảng trống |
| ---: | --- | --- |
| 20 | Persistence PostgreSQL và schema/migrations | Chưa có driver/JPA/JDBC adapter/migration runner trong POM, chưa có SQL executable; `database/README.md` cũng ghi chưa triển khai |
| 21 | Anonymous behavior profile và login merge | Có servlet anonymous session nhưng không có `VisitorSession`/`BehaviorProfile`/`ProfileToken` nghiệp vụ hoặc merge cart/wishlist/history |
| 22 | Behavior event và projection real-time | Chưa có `/events`, event store, dedup event, projection, minimum-token/read-after-event |
| 23 | Wishlist | Chưa có model/service/controller/repository workflow wishlist |
| 24 | Recommendation orchestration và Python integration | Chưa có RecommendationGateway HTTP/stub, query endpoint, snapshot input, validation/version/timeout/fallback/delivery theo contract 05 |
| 25 | Purchase event và recommendation attribution | Chưa có purchase producer một lần/order line, delivery store, impression/click attribution; DEMO order không chứng minh mua hàng live |

Ngoài 25 nhóm nghiệp vụ này, readiness/health, metrics, rate limiting, OpenAPI/schema executable, CI nghiệm thu và benchmark latency chưa được hoàn thiện. Hiện có request ID và mapper lỗi, chưa đủ để coi observability/operations hoàn tất. Gateway thật, retry payment qua HTTP, callback, automatic reconciliation và reservation TTL vẫn là phần thiếu xuyên suốt nhóm checkout/payment/shipping/refund.

### API inventory hiện có trong source

**15 cặp method/path** trong 3 REST controller; `ApiErrors` là advice và `RequestContextFilter` là filter, không phải hai nhóm API bổ sung. Base path `/api/v1`:

| Controller | Endpoint |
| --- | --- |
| Account — 6 | POST `/session`, `/auth/register`, `/auth/login`, `/auth/logout`; GET và PATCH `/users/me` |
| Catalog — 2 | GET `/catalog/articles`; GET `/catalog/articles/{id}` |
| Commerce — 7 | GET `/cart`; PUT/DELETE `/cart/items/{skuId}`; POST/GET `/orders`; GET `/orders/{id}`; POST `/orders/{id}/cancel` |

## 5. Cấu trúc OOP và vị trí áp dụng

### 5.1. Sơ đồ kế thừa, hiện thực interface và composition

```mermaid
classDiagram
    BaseEntity <|-- User
    User <|-- Customer
    User <|-- Staff
    Staff <|-- Manager
    BaseEntity <|-- Voucher
    Voucher <|-- FixedVoucher
    Voucher <|-- PercentVoucher
    BaseEntity <|-- ChangeRequest
    ChangeRequest <|-- ProductChangeRequest
    ChangeRequest <|-- PriceChangeRequest
    ChangeRequest <|-- StockChangeRequest
    Customer "1" *-- "1" Cart
    Cart "1" *-- "0..*" CartItem
    Product "1" *-- "0..*" ProductVariant
    Product --> Category
    CartItem --> ProductVariant
    Order --> Customer
    Order "1" *-- "1..*" OrderItem
    Order "1" *-- "1" Payment
    Order --> Voucher
    OrderItem --> ProductVariant
    Order --> Shipment
    Repository <|.. InMemoryRepository
    UnitOfWork <|.. InMemoryUnitOfWork
    CurrentIdentity <|.. SpringIdentity
    CredentialHasher <|.. SpringCredentialHasher
    PaymentGateway <|.. SimulatedPaymentGateway
    ShippingProvider <|.. SimulatedShippingProvider
    OrderService --> Repository
    OrderService --> UnitOfWork
    OrderService --> PaymentGateway
    OrderService --> ShippingProvider
    class Repository {
        <<interface>>
    }
    class UnitOfWork {
        <<interface>>
    }
    class PaymentGateway {
        <<interface>>
    }
```

Sơ đồ rút gọn, không liệt kê mọi subclass của BaseEntity. Order liên kết Customer/ProductVariant/Voucher để cập nhật cùng snapshot RAM; ranh giới aggregate hiện còn rộng, chưa phải mỗi aggregate chỉ giữ ID của aggregate khác.

### 5.2. Bốn tính chất OOP

| Tính chất | Chỗ áp dụng thật | Ý nghĩa trong chương trình |
| --- | --- | --- |
| **Đóng gói** | `Cart.items` private; `CartItem.setQuantity` package-private; `Product.changePrice/updateInfo` và SKU stock mutator package-private; `Order.status` private và đổi qua confirm/ship/deliver/cancel/refund | Caller phải dùng hành vi có kiểm tra quantity, stock, revision và state; không có public setter tùy ý cho trạng thái chính |
| **Trừu tượng** | Abstract `User`, `Voucher`, `ChangeRequest`; các interface Repository, UnitOfWork, CurrentIdentity, CredentialHasher, PaymentGateway, ShippingProvider | Service chỉ cần hợp đồng đọc/lưu/transaction/charge…; không cần biết map RAM, SecurityContext hay thuật toán password |
| **Kế thừa** | `Customer extends User`, `Staff extends User`, `Manager extends Staff`; hai loại Voucher; ba loại ChangeRequest; các entity kế thừa BaseEntity; exception hierarchy | Tái sử dụng identity/equality/profile/status và khung xử lý chung; manager có thể dùng chức năng staff do kiểm tra `Staff.class.isInstance` |
| **Đa hình** | `Voucher.calculateDiscount()` gọi `computeDiscount()` được override; `ChangeRequest.approve()` gọi `apply()` của từng subclass; `User.getRole()` khác theo subclass; gateway/repository được thay bằng adapter/fake trong test | Cùng lời gọi nhưng thực thi giảm tiền cố định/giảm phần trăm, cập nhật sản phẩm/giá/tồn, hoặc dùng dependency thật/giả lập khác nhau |

Ví dụ đa hình cụ thể: `Order` giữ trường kiểu `Voucher`; khi checkout gọi `voucher.calculateDiscount(...)`, subclass `FixedVoucher` trả số tiền cố định, còn `PercentVoucher` tính phần trăm và áp trần. `Order` không cần một chuỗi `if instanceof` để tính từng loại giảm giá.

`ChangeRequest.approve()` là `final`: kiểm tra pending → gọi `apply()` → ghi trạng thái/reviewer. Chỉ bước áp dụng thay đổi được override. Đây là **Template Method** rõ ràng trong code. Voucher cũng có khung kiểm tra chung và bước tính giảm riêng.

### 5.3. Các kỹ thuật thiết kế bổ sung

- **Composition:** Customer sở hữu Cart; Cart sở hữu CartItem; Product sở hữu SKU; Order sở hữu Payment và OrderItem. Những quan hệ “có một” này không cần kế thừa.
- **Value object:** `Money` và `Address` là record bất biến với validation. Money dùng BigDecimal scale 2 và currency, equality theo giá trị; BaseEntity dùng UUID/equality theo class + ID. `PriceQuote` hiện là entity lưu server với ID/expiry, dù design từng liệt kê quote trong nhóm value object.
- **Dependency injection / inversion:** Constructor của service nhận Repository/UnitOfWork/gateway/policy; `BackendConfiguration` lắp adapter. Regression test thay gateway bằng bản có latch và repository bằng bản ném lỗi để kiểm tra concurrency/rollback.
- **Repository và Unit of Work:** Tách nơi lưu trữ và ranh giới nguyên tử khỏi use case. Đây là adapter RAM tự viết; không phải Spring Data JPA hoặc `@Transactional` trên database.
- **State machine:** `OrderStatus.canChangeTo()` mô tả chuyển trạng thái; Order/Payment bổ sung guard liên quan payment, reservation, shipment và refund.
- **DTO mapping:** ApiViews tách response khỏi entity graph và password hash. Request checkout tái dùng value object `Address`, nên chưa phải mọi DTO request đều độc lập hoàn toàn với model.

### 5.4. Đánh giá SOLID và giới hạn OOP

Phân chia controller/service/domain/adapter đã thể hiện SRP và DIP khá rõ; Voucher/ChangeRequest cho phép bổ sung hành vi qua subclass, hỗ trợ OCP. Manager thay được Staff trong luồng staff đang phù hợp với cách cấp quyền hiện tại; chưa có test hợp đồng đủ để tuyên bố toàn bộ code đã chứng minh LSP/ISP/SOLID.

Những điểm nên giữ khi mở rộng:

1. Domain không import Spring/JPA/HTTP/JavaFX; không đưa HTTP client Python vào entity.
2. Không tạo abstract BaseService hoặc interface cho mọi class chỉ để tăng số lượng mẫu thiết kế.
3. `Order.getPayment()` trả object có public mutator và nhiều model trả reference mutable. DTO và snapshot RAM hiện giảm rủi ro thoát state, nhưng riêng unmodifiable collection không làm phần tử bất biến. Nên thu hẹp quyền đổi payment hoặc đưa hành vi qua aggregate Order.
4. `UnitOfWork.snapshot()` và generic `Serializable` làm application port gắn với yêu cầu deep-copy của adapter demo. Chuyển sang PostgreSQL cần thiết kế persistence/rehydration/receipt DTO rõ ràng, không chỉ thay tên adapter.
5. Product/Order/ChangeRequest giữ object graph liên kết rộng. JPA/persistence tương lai cần mapping và transaction boundary riêng; domain object chưa tự trở thành persistence entity.

## 6. Đối chiếu 13 phát hiện cũ

| Mã cũ | Trạng thái kiểm tra lại |
| --- | --- |
| R01 — Module rời | Source đã vào module Maven và compile; **bootstrap hiện bị hỏng do mất MainApplication**, chưa nghiệm thu HTTP được |
| R02 — Không rollback checkout | Test lỗi repository xác nhận stock/cart/voucher/receipt được giữ nguyên trong RAM |
| R03 — Double charge | Test hai luồng claim xác nhận chỉ một charge và gateway chạy ngoài UnitOfWork lock; chưa chứng minh gateway tài chính thật/multi-instance |
| R04 — Hồi sinh user xóa | Test tombstone và save không insert ngầm pass |
| R05 — Tin actor caller | Service dùng CurrentIdentity/AccessPolicy; test anonymous/ID không đăng ký/sai role pass; HTTP test bị bootstrap chặn |
| R06 — Giá tăng âm thầm | Test PRICE_CHANGED trước charge và không mất giỏ/stock pass |
| R07 — Payment lỗi tiêu kho/voucher | Test definite decline trả stock/voucher, giữ giỏ, retry service pass; reservation TTL và đối soát unknown vẫn thiếu |
| R08 — Stock approval cũ | Test stale stock revision bị từ chối và request giữ PENDING pass |
| R09 — Confirm online chưa paid | Domain có guard; regression test gọi confirm đơn online unpaid bị từ chối pass |
| R10 — Đơn hủy tạo co-purchase | Code lọc DELIVERED+PAID; test loại đơn COD đã hủy pass; chưa có test đủ mọi nhánh recommendation |
| R11 — Money overflow | Test giá trị vượt long và trộn currency pass |
| R12 — Update staff một phần | Test position không hợp lệ giữ tên gốc pass |
| R13 — Bestseller gộp trùng tên | Test hai article cùng tên được thống kê riêng pass; ngày báo cáo vẫn cần phân biệt ngày đơn/ngày thu/ngày refund |

Các lỗi cũ phần lớn đã có sửa chữa thực chất; không nên tiếp tục báo tất cả R01–R13 là lỗi còn nguyên. Ngược lại, 18 regression test xanh không thay cho HTTP integration, database transaction hay nghiệm thu recommendation/real-time.

## 7. Những việc ưu tiên tiếp theo

1. **P1 — Sửa bootstrap trước:** khôi phục hoặc thay thế entry point ở package gốc `group3`, có `@SpringBootApplication` và `main`; chạy lại `clean verify` và ba HTTP test. Sau đó mới xác nhận API thực sự chạy và JAR đóng gói được.
2. **Đồng bộ tài liệu trạng thái:** README backend/09 cần phản ánh kết quả build mới; giữ báo cáo 21/10 làm lịch sử, không dùng làm checklist lỗi hiện tại.
3. **Theo lát cắt sản phẩm đã thiết kế:** PostgreSQL + migrations/catalog identity → behavior/profile/dedup/merge → recommendation HTTP/stub và delivery/fallback → Popularity/Content thực, rồi nghiệm thu freshness/latency. Không coi heuristic related hiện tại là Hybrid đã xong.
4. **Đóng các API còn thiếu theo phạm vi nhóm chọn:** search/filter/sort, đổi mật khẩu, quản trị/kho/phê duyệt/giao hàng/refund/report. Có service chưa đồng nghĩa frontend sử dụng được chức năng.
5. **Trước LIVE:** bổ sung provider thật, callback đã xác minh, payment retry API, reconciliation, reservation TTL, durability và kiểm thử cạnh tranh bằng DB. Đây là phần triển khai tiếp theo, không phải bằng chứng lỗi đã gây thu tiền thật.
6. **Giới hạn vận hành demo:** GET cart tạo quote mới mỗi lần, receipts có hạn kiểm tra 24 giờ nhưng chưa có cleanup; toàn state bị deep-copy và khóa chung mỗi transaction. Cần retention/cleanup và thay adapter khi dữ liệu tăng; chưa có benchmark để khẳng định throughput hoặc memory ceiling.


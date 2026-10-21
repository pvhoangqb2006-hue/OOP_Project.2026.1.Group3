# Thiết kế domain và OOP

## Cách áp dụng OOP

Encapsulation: trạng thái chỉ thay đổi qua hành vi có kiểm tra bất biến. `Cart.addItem` kiểm tra quantity/owner/state; không public setter cho toàn bộ trường. Abstraction: use case làm việc với `RecommendationGateway`, không biết HTTP/FastAPI. Polymorphism: HTTP adapter, stub và adapter test thực hiện cùng port. Composition: phối hợp `EligibilityPolicy`, `ProfileAssembler`, `FallbackProvider`; tránh cây kế thừa sâu hoặc lớp `BaseService<T>` chung cho mọi module.

Domain chịu quy tắc nghiệp vụ; application chịu thứ tự thao tác và transaction; infrastructure chịu I/O; API chịu DTO và HTTP. Việc kiểm tra quyền sở hữu nằm tại biên use case và dùng domain invariant khi phù hợp, không chỉ dựa vào frontend.

## Entity, aggregate và value object

| Aggregate / entity | ID và nội dung chính | Hành vi / bất biến |
| --- | --- | --- |
| `UserAccount` | `UserId`, credential reference, trạng thái | Tài khoản bị khóa không được thao tác như đang hoạt động; mật khẩu chỉ ở identity adapter |
| `VisitorSession` | `SessionId`, subject, expiresAt, trạng thái | `expire`, `rotate`; session đóng không nhận hành vi mới |
| `Article` | `ArticleId`, metadata, trạng thái catalog | ID chuỗi bất biến; xuất bản phải đủ metadata bắt buộc |
| `Sku` | `SkuId`, articleId, thuộc tính biến thể, Money, availability | Một SKU thuộc một article; unknown availability khác in-stock |
| `Cart` | `CartId`, owner, lines, revision | `setQuantity`, `removeItem`; quantity > 0, unique SKU, tính lại giá từ server |
| `Wishlist` | owner và article IDs | Thêm/xóa idempotent; thêm lại món đã có không sinh tín hiệu wishlist mới |
| `Order` | `OrderId`, owner, lines snapshot, total, trạng thái | `confirmDemo`, `markPaid`, `cancel`; chỉ chuyển trạng thái hợp lệ |
| `BehaviorEvent` | EventId, identity lúc nhận, article, loại, thời gian, nguồn | Bất biến sau commit; event ID trùng payload được nhận diện là retry |
| `BehaviorProfile` | ProfileId, owner, revision, summary | `apply`, `linkAnonymous`; tăng revision khi nhận event mới hoặc merge; chống double-count |
| `SessionProjection` | SessionId, revision, history ngắn hạn | Giữ thời gian sự kiện; không dùng thứ tự request đến làm thứ tự hành vi |
| `RecommendationDelivery` | RecommendationId, owner/session, snapshot token, items cuối | Snapshot bất biến để attribution; item position là thứ tự đã trả frontend |

`BehaviorProfile` và `SessionProjection` phối hợp trong một transaction; không tải toàn bộ event log vào aggregate. Collection lịch sử được giới hạn, summary có thể lưu riêng với cùng revision commit.

Value object dùng equality theo giá trị và không có setter: `ArticleId`, `UserId`, `SessionId`, `Money`, `Quantity`, `PriceQuote`, `ProfileToken`, `RecommendationContext`, `EventTime`, `CatalogRevision`. Revision là số nguyên không âm trong domain/database và serialize thành chuỗi số ở JSON. `Money` dùng decimal chính xác và currency, không dùng float/double để tính tiền.

## Sơ đồ lớp phần recommendation

```mermaid
classDiagram
    class RecommendController
    class RecommendUseCase {
        recommend(identity, query)
    }
    class ProfileReader {
        <<interface>>
        snapshot(identity, minimumToken)
    }
    class RecommendationGateway {
        <<interface>>
        rank(snapshot, context, budget)
    }
    class CatalogQuery {
        <<interface>>
        hydrateEligible(articleIds, context)
    }
    class FallbackProvider {
        <<interface>>
        candidates(context, excludeIds)
    }
    class DeliveryRepository {
        <<interface>>
        save(delivery)
    }
    class HttpRecommendationGateway
    class StubRecommendationGateway
    class ProfileToken
    class RecommendationDelivery
    RecommendController --> RecommendUseCase
    RecommendUseCase --> ProfileReader
    RecommendUseCase --> RecommendationGateway
    RecommendUseCase --> CatalogQuery
    RecommendUseCase --> FallbackProvider
    RecommendUseCase --> DeliveryRepository
    HttpRecommendationGateway ..|> RecommendationGateway
    StubRecommendationGateway ..|> RecommendationGateway
    RecommendationDelivery *-- ProfileToken
```

## Use case và collaborators

| Use case | Trách nhiệm | Collaborators chính |
| --- | --- | --- |
| `StartSession` | Workflow tạo anonymous profile và session an toàn trong một transaction | ProfileLifecycle, SessionService, Clock qua interface công khai |
| `RecordBehavior` | Deduplicate, kiểm tra thời gian, ghi log và áp hồ sơ | EventRepository, ProfileRepository, SessionProjectionRepository, EventAdmissionPolicy |
| `GetRecommendations` | Lấy snapshot, gọi model, lọc/hydrate, bổ sung fallback, ghi delivery | ProfileReader, RecommendationGateway, CatalogQuery, FallbackProvider, DeliveryRepository |
| `ChangeCart` | Kiểm tra SKU, cập nhật line và phát sinh event khi lượng tăng | CartRepository, CatalogQuery, RecordBehavior |
| `ChangeWishlist` | Thay đổi membership, ghi event cho lần thêm mới | WishlistRepository, CatalogQuery, RecordBehavior |
| `CreateOrder` | Xác minh quote, chụp giá/line từ server, kiểm tra cart revision và tạo đơn | OrderRepository, CartService, CatalogQuery, QuoteVerifier, IdempotencyStore |
| `ConfirmPayment` | Xác minh kết quả payment, chuyển PAID một lần, sinh purchase từng line | PaymentVerificationPort, OrderRepository, RecordBehavior |
| `LoginMerge` | Xác thực, khóa identity cũ/mới, nối hồ sơ, chuyển cart/wishlist, xoay session | Identity services và module facade; cùng DB transaction sau xác thực |

`EventAdmissionPolicy` chỉ quyết định event hợp lệ, có được áp vào hồ sơ và cách xử lý trễ. Nó không chọn trọng số Content/CF/Sequential. `FallbackProvider` Java chỉ cung cấp danh sách dự phòng đã xuất hoặc curated, không tái triển khai Hybrid.

## Áp dụng SOLID có giới hạn

| Quy tắc | Cách thể hiện | Dấu hiệu cần tránh |
| --- | --- | --- |
| Single responsibility | Controller mapping HTTP; use case điều phối; domain giữ invariant | Controller chứa SQL và công thức ranking |
| Open/closed | Thay HTTP gateway bằng adapter khác qua port ổn định | Thêm model mới phải sửa controller frontend |
| Liskov substitution | Stub/HTTP cùng quy tắc validation, timeout/error và ordered IDs | Stub âm thầm trả entity khác contract |
| Interface segregation | `CatalogQuery` khác `CatalogAdministration`; reader khác writer | Một interface database chứa hàng chục chức năng không liên quan |
| Dependency inversion | Application định nghĩa port, infrastructure triển khai | Domain import client HTTP hoặc Spring Data repository |

Không cần interface cho mọi class. Chỉ dùng port tại biên I/O hoặc điểm thay thế có ý nghĩa. Constructor injection; DTO/snapshot bất biến; tránh service locator và trạng thái người dùng trong singleton.

## Mapping và lỗi

HTTP DTO → command/query → domain/value object; result → response DTO. Persistence adapter chuyển domain sang JPA entity; domain không mang lazy-loading proxy. HTTP model adapter kiểm tra schema/version rồi mới chuyển thành `RankedCandidates`.

Domain phát lỗi có nghĩa như `InvalidQuantity`, `SessionExpired`, `ProfileTokenMismatch`, `IdempotencyConflict`. API mapper chuyển chúng sang status và problem code ổn định. Không để stack trace, SQL exception hoặc lỗi Python thô thành response khách.

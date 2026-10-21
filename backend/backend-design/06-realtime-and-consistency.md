# Luồng real-time và tính nhất quán

## 1. Event → profile → recommendation

```mermaid
sequenceDiagram
    participant UI as Frontend
    participant API as Java Backend
    participant DB as PostgreSQL
    participant ML as Python Model Service
    UI->>API: POST /events (event_id)
    API->>DB: Transaction: session check + dedup + event + projections
    DB-->>API: Commit + ProfileToken T
    API-->>UI: accepted / duplicate + T
    UI->>API: recommendations/query (minimum T)
    API->>DB: Short consistent snapshot >= T
    DB-->>API: Profile + catalog revision
    Note over API,DB: Kết thúc transaction trước HTTP inference
    API->>ML: Snapshot + token + context + budget
    ML-->>API: Candidates + exact token echo + versions
    API->>DB: Filter/hydrate current catalog, persist final delivery
    DB-->>API: Committed delivery
    API-->>UI: Products + recommendation_id + token used
    UI->>API: Impression khi card thực sự hiển thị
```

Read-after-event được bảo đảm bởi commit trước ACK, đọc primary và token tối thiểu, không chỉ bởi HTTP status nhanh. V1 không dùng read replica có lag cho profile path. Nếu database lỗi hoặc snapshot không đáp ứng minimum, trả lỗi rõ thay vì kết quả cũ.

Khi có event mới trong lúc inference, response vẫn có thể hợp lệ với snapshot đã pin và token >= minimum. Nó không khẳng định chứa event phát sinh sau snapshot. UI dùng thứ tự request/context để loại response cũ; muốn dùng event mới thì gửi query mới với token mới.

## 2. Dedup và thời gian

`event_id` unique toàn hệ thống. Cùng ID và fingerprint trả original receipt; cùng ID khác fingerprint hoặc owner trả lỗi conflict chung, không tiết lộ event của người khác. Concurrency được giải quyết bằng constraint và khóa transaction, không chỉ kiểm tra tồn tại trước insert.

Timestamp browser có thể lệch. `received_at` là thời gian server; `occurred_at` là thời gian hành vi được khai báo. V1 từ chối quá 5 phút trong tương lai, giữ log nhưng không áp vào hồ sơ khi quá 24 giờ trễ. Trong cửa sổ, sắp lại/rebuild phần projection bị ảnh hưởng; không append rồi coi event trễ là mới nhất. Không coi impression là bằng chứng không thích hoặc click lặp là nhiều sở thích độc lập.

Hai event cùng timestamp là nhóm đồng thời; deterministic sort theo event_id chỉ phục vụ tái lập. H&M cùng ngày là nhóm theo ngày, không tạo thứ tự trong ngày. Policy model có trách nhiệm dùng time precision đúng.

## 3. Cart/wishlist và purchase

Cart PUT dùng quantity tuyệt đối và If-Match. Nếu quantity tăng, backend tạo một event add_to_cart mô tả phần tăng; giảm/xóa không tạo event tăng sở thích. Wishlist PUT chỉ sinh event khi chuyển absent → present. Lịch sử này không phải trạng thái cart/wishlist hiện tại.

Event nghiệp vụ và mutation commit cùng nhau; response nghiệp vụ có profile_token mới. HTTP retry với Idempotency-Key trả kết quả cũ, không phát event lại. Client không gọi `/events` cho cùng hành động nghiệp vụ.

Order state machine đề xuất:

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: Tạo đơn LIVE
    PENDING_PAYMENT --> PAID: Payment đã xác minh
    PENDING_PAYMENT --> CANCELLED: Hủy hợp lệ
    [*] --> DEMO_CONFIRMED: Xác nhận trong chế độ DEMO
    PAID --> REFUNDED: Quy trình hoàn tiền mở rộng
```

LIVE purchase phát sinh một lần khi chuyển PAID; một event cho mỗi order_line, chứa quantity và source=live. Payment callback trễ không cần session browser còn sống: gắn user/profile đã xác định từ order, session_id nullable. Unique nghiệp vụ `(order_line_id, event_type=purchase)` chống callback lặp. Chỉ server tin cậy được tạo event không session. DEMO_CONFIRMED tạo event source=demo_manual/synthetic theo producer, không đi vào tập dữ liệu live.

Refund là nghiệp vụ tương lai cần event bù có schema riêng; không xóa purchase lịch sử. V0.1 chưa triển khai thanh toán thật/giữ chỗ kho. Để triển khai LIVE checkout phải thiết kế reservation và cuộc đua stock trước khi bật mua hàng.

## 4. Đăng nhập và nối hồ sơ

Chỉ nối profile anonymous vào profile user vừa xác thực. Login lại cùng user không union lại; chuyển sang user khác phải logout trước, không merge hai user profile.

1. Xác thực tài khoản. Dùng identity thực của backend; không nhận profile đích từ body.
2. Khóa profile anonymous và profile user theo thứ tự ID, kiểm tra session cũ còn hoạt động. Khóa session/cart sau profile theo quy ước chung.
3. Với event của anonymous chưa có trong profile user, thêm membership và cập nhật summary tương ứng. Không cộng toàn bộ summary hai lần; union theo event_id. Giữ observed_profile_id/source/thời gian gốc trong event log.
4. Merge wishlist theo union article. Cart cùng SKU cộng quantity trong giới hạn 99; nếu vượt giới hạn, giữ mức 99 và trả `merge_adjustments` để UI báo rõ; SKU không còn hợp lệ giữ dạng unavailable để khách xem/xóa, không tự mua.
5. Đóng session cũ, đánh dấu anonymous profile merged_into, tạo session mới thuộc user. Chuyển các event trong cửa sổ của phiên hiện tại sang session_event mới bằng union, tạo session projection mới. Tăng user profile revision; session mới có revision riêng.
6. Commit rồi rotate cookie/CSRF; trả profile token mới, cart và merge_adjustments nếu có.

Profile token cũ không hợp lệ cho session mới. Event đang bay: nếu đã commit trước merge thì được chuyển đúng một lần; nếu merge đóng session trước thì request cũ bị từ chối. Frontend không gửi lại tự động với session mới. Impression/click gắn delivery cũ cần tải đề xuất mới sau login; không tái gán attribution khác chủ thể.

Logout đóng session, không xóa lịch sử user; tạo anonymous profile/session rỗng. Một người khác dùng cùng trình duyệt không nhận đề xuất từ user trước. Request đang bay được kiểm tra lại session trước ghi delivery/trả dữ liệu cá nhân; nếu session đã đóng thì hủy response với 401. UI luôn bỏ response của generation/session cũ dù logout xảy ra sau kiểm tra cuối của server.

## 5. Snapshot, model version và catalog

ProfileReader đọc token, session history, summary và catalog revision trong snapshot ngắn nhất quán. Java không giữ khóa trong lúc model tính. Python pin release và echo đúng token; mismatch là lỗi contract.

Khi Python thiếu catalog revision phù hợp, trả mismatch; Java fallback theo catalog hiện hành. Khi item bị deactivate trong lúc inference, Java lọc cuối và lưu revision cuối. Stock kiểm tra ở recommendation chỉ là trạng thái tại thời điểm đọc; checkout phải kiểm tra lại.

Delivery lưu item cuối cùng đã được Java lọc và đánh lại vị trí. Attribution kiểm tra event.article_id/position thuộc delivery và cùng session; không dùng raw rank Python cho impression.

## 6. Cache và queue về sau

V1 chạy không có recommendation cache để kiểm chứng semantics trước. Nếu thêm cache, key ít nhất gồm profile_id/revision, session_id/revision, placement/context, limit, mode, catalog revision, eligibility policy, model release, Hybrid policy và profile selection policy. Cần thêm as-of time bucket cùng TTL đã đo để giới hạn độ cũ do thời gian trôi/cửa sổ lịch sử đổi dù revision không tăng. Cache hit vẫn lọc lại catalog và tạo delivery ID riêng cho lần phục vụ.

Profile cache chỉ được cập nhật/invalidate sau DB commit; nếu không chứng minh được cache revision đáp ứng minimum, đọc primary. Không trả cache user cũ khi login/logout. Không cache credential hoặc response chứa dữ liệu của user dưới key chung.

Nếu event chuyển sang async, thay contract: ACK gồm pending/projection watermark; query có minimum phải đợi trong budget hoặc trả PROFILE_NOT_READY. Dùng outbox trong transaction và idempotent consumer; không coi queue đã nhận là profile đã áp dụng. Đây là thay đổi semantics cần version/contract test, chưa nằm trong v1 đồng bộ.

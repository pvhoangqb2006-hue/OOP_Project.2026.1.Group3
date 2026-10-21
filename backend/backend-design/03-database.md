# Thiết kế database logic

PostgreSQL là lựa chọn cơ sở. Đây là mô hình logic để thảo luận và tạo migration về sau; chưa có DDL. Module sở hữu bảng và chỉ công khai thao tác qua application interface.

## Quan hệ chính

```mermaid
erDiagram
    USER_ACCOUNT o|--o{ VISITOR_SESSION : authenticates
    PROFILE ||--o{ VISITOR_SESSION : owns
    ARTICLE ||--o{ SKU : has
    PROFILE ||--o{ BEHAVIOR_EVENT : observed_for
    VISITOR_SESSION ||--o{ BEHAVIOR_EVENT : originates
    ARTICLE ||--o{ BEHAVIOR_EVENT : concerns
    PROFILE ||--o{ PROFILE_EVENT : includes
    BEHAVIOR_EVENT ||--o{ PROFILE_EVENT : contributes
    PROFILE ||--o{ CART : owns
    CART ||--o{ CART_LINE : contains
    SKU ||--o{ CART_LINE : references
    USER_ACCOUNT ||--o{ CUSTOMER_ORDER : places
    CUSTOMER_ORDER ||--|{ ORDER_LINE : snapshots
    VISITOR_SESSION ||--o{ RECOMMENDATION_DELIVERY : requests
    RECOMMENDATION_DELIVERY ||--o{ RECOMMENDATION_ITEM : contains
    ARTICLE ||--o{ RECOMMENDATION_ITEM : references
```

ERD lược bỏ bảng kỹ thuật và summary; bảng dưới là danh mục đầy đủ hơn. Quan hệ `observed_for` trên event giữ profile tại thời điểm nhận; membership `profile_event` phục vụ nối danh tính mà không sửa sự thật lịch sử.

## Các bảng đề xuất

| Bảng / module | Trường chính | Khóa và ràng buộc |
| --- | --- | --- |
| `user_account` / identity | id UUID, email_normalized, credential_hash hoặc external_subject, status, created_at | PK id; unique email đã chuẩn hóa nếu đăng nhập email; không lưu mật khẩu rõ |
| `profile` / behavior | id UUID, owner_kind ANONYMOUS/USER, user_id nullable, revision bigint, schema_version, merged_into nullable | Unique user_id khi USER; revision >= 0; profile đã merge không nhận event mới |
| `visitor_session` / identity | id UUID, token_hash, profile_id, user_id nullable, status, created_at, last_activity_at, expires_at, absolute_expires_at | Unique token_hash; user/profile phải cùng owner; session ID không phải credential |
| `session_projection` / behavior | session_id, revision, projection_schema_version, bounded_summary | PK/FK session_id; revision >= 0 |
| `article` / catalog | article_id text, title, description, attributes, image_url, status, source, updated_at | PK article_id; không cast sang số; metadata thiếu được biểu diễn rõ |
| `sku` / catalog | sku_id UUID, article_id, variant_key, attributes, unit_price decimal nullable, currency nullable, availability, available_quantity nullable | Unique article_id + variant_key; giá >= 0 khi có; quantity >= 0 khi có; currency đi cùng giá |
| `catalog_state` / catalog | singleton_id, revision bigint, updated_at | Một hàng; tăng cùng transaction sửa catalog liên quan phục vụ |
| `cart` / cart | id UUID, profile_id, status ACTIVE/CONVERTED/ABANDONED, revision | Unique partial index một ACTIVE cart/profile |
| `cart_line` / cart | cart_id, sku_id, quantity, updated_at | PK cart_id + sku_id; quantity 1..99 theo thiết kế v0.1 |
| `wishlist_item` / wishlist | profile_id, article_id, created_at | PK profile_id + article_id |
| `customer_order` / order | id UUID, user_id, status, mode DEMO/LIVE, currency, total, created_at, paid_at | Order phải thuộc user đã xác thực; total >= 0; transition do domain kiểm soát |
| `order_line` / order | id UUID, order_id, sku_id, article_id, title_snapshot, unit_price, quantity, line_total | Snapshot giá/tên bất biến; quantity > 0; line_total = unit_price × quantity |
| `behavior_event` / behavior | event_id UUID, observed_profile_id, session_id nullable, article_id, event_type, occurred_at, received_at, source, payload_hash, recommendation_id nullable, position nullable, order_line_id nullable, quantity nullable, application_status, receipt_profile_token | PK event_id; session bắt buộc với browser event; FK article; unique partial order_line_id cho purchase; quantity > 0 khi có |
| `profile_event` / behavior | profile_id, event_id, applied_at | PK profile_id + event_id; nối event duy nhất vào profile, chống double-count khi merge |
| `session_event` / behavior | session_id, event_id | PK session_id + event_id; dùng chuyển tập event đang hoạt động khi login xoay session |
| `profile_article_daily` / behavior | profile_id, article_id, event_date UTC, counts_by_type, last_times_by_type, purchase_quantity | PK profile_id + article_id + event_date; projection tái tạo được, cập nhật cùng profile revision |
| `recommendation_delivery` / recommendation | id UUID, profile_id, session_id, request_id, profile_token, catalog_revision_input, catalog_revision_final, model_versions, policy_version, status, reasons, created_at | Lưu snapshot token và tập item cuối trong một transaction |
| `recommendation_item` / recommendation | recommendation_id, position, article_id, origin | PK recommendation_id + position; unique recommendation_id + article_id; position bắt đầu 1 |
| `idempotency_record` / module thao tác | subject_id, operation, key, payload_hash, response_status, response_body, created_at, expires_at | Unique subject_id + operation + key; ghi cùng mutation; browser event dùng event_id riêng |
| `fallback_release` / recommendation | version text, catalog_revision, kind, cutoff nullable, created_at, active | Release bất biến; chỉ một release active trong phạm vi catalog/mode |
| `fallback_item` / recommendation | release_version, article_id, rank | Unique release + article; unique release + rank; vẫn phải lọc catalog live |

`profile`, session_projection và daily summary có chủ sở hữu module behavior nhưng identity giữ quan hệ session. ProfileReader tổng hợp các bucket ngày trong cửa sổ 365 ngày lịch UTC, kể cả ngày hiện tại, để tạo article_summaries; không dùng counter toàn thời gian rồi giả là rolling window. Số ngày mua là số bucket có purchase. Không cần tăng revision chỉ vì thời gian trôi; requested_at và selection policy xác định cửa sổ snapshot.

Các FK liên module bảo đảm dữ liệu, không cấp quyền cho module tùy ý sửa bảng nhau. DB role của model service không có quyền vào schema này. `receipt_profile_token` lưu token lúc commit để retry event trả đúng receipt gốc; purchase không có session lưu token profile-only nội bộ và không trả qua browser event API.

## Mô hình sản phẩm và dữ liệu H&M

- `article_id` là đơn vị recommendation; `sku_id` là đơn vị mua/giỏ hàng. Một article có thể có nhiều SKU về size hoặc lựa chọn biến thể nếu dữ liệu thật cung cấp.
- H&M article ID được giữ nguyên. Không suy size, tồn kho hoặc giá hiện tại từ giao dịch lịch sử.
- Article chỉ có metadata vẫn được browse và dùng trong demo recommendation; nếu thiếu giá/availability đáng tin cậy thì `purchasable=false`. Muốn demo cart phải seed SKU/giá/availability có nguồn `synthetic` rõ ràng.
- Catalog có `ACTIVE/INACTIVE`; availability SKU có `IN_STOCK/OUT_OF_STOCK/UNKNOWN`. Chế độ LIVE chỉ đề xuất mua được theo eligibility; chế độ DEMO được phép hiển thị UNKNOWN với nhãn phù hợp và `purchasable=false`. Article có availability IN_STOCK nếu có SKU mua được; nếu mọi SKU đều biết hết hàng thì OUT_OF_STOCK; thiếu SKU hoặc còn trạng thái chưa xác định thì UNKNOWN. Giá card là giá thấp nhất của SKU mua được cùng currency, hoặc null; API ghi đây là giá từ, checkout luôn chọn SKU cụ thể.
- Không xóa vật lý article/SKU đã được order/event tham chiếu; deactivate. Chính sách xóa hoặc ẩn danh dữ liệu cá nhân được thiết kế riêng trước triển khai thật.
- Customer ID H&M là namespace nghiên cứu; không lưu vào `user_account.id` hay tự nối với email người dùng web. Adapter benchmark tách khỏi database nghiệp vụ.

## Profile token thống nhất

Token gồm `profile_id`, `profile_revision`, `session_id`, `session_revision`. Hai revision đều serialize thành chuỗi số. Không so sánh token của profile/session khác nhau bằng số revision. Token là tham chiếu trạng thái, không phải bằng chứng được cấp quyền.

Event browser mới được chấp nhận tăng profile_revision và session_revision đúng một lần, kể cả event chỉ được giữ log vì quá trễ. Trong trường hợp đó token mới xác nhận event đã được xem xét; `application_status=logged_only_late` cho biết không dùng vào sở thích hiện tại. Duplicate không tăng revision. Purchase backend tăng profile_revision; chỉ cập nhật session hiện hành nếu có liên kết hợp lệ và session vẫn mở, không mở lại session cũ.

## Transaction và cạnh tranh

| Thao tác | Atomic boundary / cách xử lý |
| --- | --- |
| Browser event | Xác minh session đang mở, khóa profile rồi session_projection, insert event + memberships + summary + revisions, commit rồi phản hồi |
| Cart/wishlist mutation | Idempotency record + mutation + event sinh từ backend + projection trong cùng transaction |
| Order | Khóa/kiểm tra cart revision, đọc giá server, ghi order/lines, chuyển cart, lưu idempotency result; không gọi payment trong transaction |
| Login merge | Khóa các profile theo ID tăng dần, rồi session và cart theo cùng thứ tự; union event membership, rebuild phần summary bị ảnh hưởng, chuyển ownership, rotate session, commit |
| Đọc inference snapshot | Transaction read-only REPEATABLE READ ngắn trên primary; lấy token, history, summary, catalog revision nhất quán rồi kết thúc trước HTTP |
| Ghi delivery | Transaction ngắn ghi header và toàn bộ item cuối; chỉ trả response có recommendation_id khi ghi thành công |

Với idempotency record đang được request khác tạo, unique constraint/transaction làm request sau đợi trong budget rồi đọc kết quả đã commit; hết budget trả lỗi retryable, không thực hiện mutation thứ hai. Payload khác cùng key trả 409. Lỗi trước commit không giữ bản ghi thành công.

Mọi đường ghi dùng thứ tự khóa profile → session → cart/wishlist/order theo ID ổn định. Nếu gặp deadlock/serialization conflict, rollback toàn bộ và retry giới hạn trong deadline; không retry tác động mạng. Ràng buộc unique/check vẫn là lớp bảo đảm cuối dù Java đã validate.

## Index và vận hành dữ liệu

Index khởi đầu: event `(observed_profile_id, occurred_at, event_id)`, `(session_id, occurred_at, event_id)`; `profile_event(event_id)`; order `(user_id, created_at, id)`; delivery `(session_id, created_at, id)`; article status và các trường lọc thực dùng; sku `(article_id)`.

Không index mọi key JSON hoặc tải toàn bộ lịch sử vào mỗi request. ProfileReader dùng summary và truy vấn history giới hạn. Đo query plan trước thêm index. Không ghi nhiều triệu giao dịch H&M vào event store live chỉ để phục vụ catalog demo.

Schema migration được version cùng backend; triển khai thay đổi phá vỡ theo expand → migrate/backfill → switch → contract. Retention event/delivery phải bảo đảm đủ cửa sổ attribution, dedup và snapshot training đã đăng ký. Chưa bật job xóa dữ liệu tự động khi chưa chốt chính sách tại [08](08-decisions.md).

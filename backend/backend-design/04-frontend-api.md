# Hợp đồng frontend ↔ Java

## Quy ước chung

Base path `/api/v1`; JSON `snake_case`, UTF-8; timestamp UTC RFC 3339 có `Z`. UUID dùng chuỗi chuẩn. Article ID là chuỗi không chuẩn hóa thành số. Các enum phân biệt hoa thường như định nghĩa trong bảng. Mọi trường không được liệt kê ở request bị từ chối để bắt sai schema sớm; frontend phải bỏ qua trường response bổ sung chưa dùng.

Thành công trả resource/result trực tiếp; danh sách dùng `items`, `next_cursor`. Lỗi dùng `application/problem+json`. Backend tạo `request_id` cho từng HTTP request, trả header `X-Request-Id` và đưa vào body có metadata. `recommendation_id` định danh danh sách đã trả; `event_id` chống lặp hành vi. Ba ID không thay thế nhau.

Money serialize `{ "amount": "129000.00", "currency": "VND" }`; frontend không tự tính lại tổng thanh toán từ số float. Thiếu giá dùng `price: null`, `purchasable: false`. Timestamp/ID/revision không được frontend tự biến đổi trước gửi lại.

## Session và quyền truy cập

Phương án v0.1: frontend và backend cùng origin qua reverse proxy. Cookie session opaque, `HttpOnly`, `Secure` khi HTTPS, `SameSite=Lax`; token lưu băm ở server. Browser không gửi `user_id`, `profile_id` hoặc `source` để khai nhận danh tính/nguồn. Body chứa profile token chỉ là điều kiện freshness; server vẫn đối chiếu owner từ cookie.

Session bootstrap trả CSRF token qua body/header theo cơ chế Spring Security; mọi request thay đổi trạng thái, kể cả login/logout sau bootstrap, cần token CSRF. POST bootstrap kiểm tra Origin và CORS; không chấp nhận origin tùy ý. Cookie hoặc ID do frontend tự chọn không được dùng làm session đã xác thực. API nội bộ model dùng cơ chế service credential riêng.

V0.1 đề xuất session idle 30 phút, absolute 24 giờ; server quyết định hết hạn. Impression nền không kéo dài session. Sau hết hạn phải bootstrap session mới; khách đăng nhập xác thực lại để lấy lịch sử dài hạn. UI không tự gửi lại thao tác mutation vào session mới nếu chưa xác định kết quả cũ.

## Danh mục endpoint

| Method / path | Input chính | Kết quả / lỗi đặc thù |
| --- | --- | --- |
| POST `/session` | Body rỗng; dùng cookie hiện hành nếu còn hợp lệ | 201 tạo mới hoặc 200 trả phiên đang có; session_id, authenticated, profile_token, expires_at, csrf_token |
| POST `/auth/login` | Credential theo provider đã chọn; cookie + CSRF | 200; rotate cookie, merge hồ sơ/cart/wishlist, token và CSRF mới; 401 credential sai |
| POST `/auth/logout` | Cookie + CSRF | 200; đóng phiên và tạo anonymous session/profile rỗng, trả token/CSRF mới |
| GET `/catalog/articles` | cursor, limit mặc định 20/max 50, category nếu có | 200; items, next_cursor, catalog_revision |
| GET `/catalog/articles/{article_id}` | article_id | 200 ArticleDetail; 404 không hiển thị/không tồn tại |
| POST `/events` | EventInput; chỉ view/click/impression | 201 accepted hoặc 200 duplicate; token và application_status |
| POST `/recommendations/query` | RecommendationQuery; cookie, CSRF | 200 RecommendationResult; 409 token không áp dụng; 503 không bảo đảm dữ liệu/khả dụng |
| GET `/cart` | Cookie | 200 CartView và `ETag` revision |
| PUT `/cart/items/{sku_id}` | quantity 1..99; If-Match; Idempotency-Key | 200 cart mới + ETag + profile_token; 412 cart đã thay đổi |
| DELETE `/cart/items/{sku_id}` | If-Match; Idempotency-Key | 200 cart mới; xóa món đã vắng là no-op nếu revision khớp |
| GET `/wishlist` | cursor, limit | 200 danh sách article theo created_at + article_id |
| PUT `/wishlist/items/{article_id}` | Body rỗng; Idempotency-Key | 200 membership + profile_token; đã tồn tại không tăng sở thích |
| DELETE `/wishlist/items/{article_id}` | Idempotency-Key | 200 membership=false + token; no-op nếu đã vắng |
| POST `/orders` | expected_cart_revision, quote_token; Idempotency-Key | 201 order thuộc user; 401 nếu anonymous; 409 giá/stock/cart/quote không phù hợp |
| GET `/orders` | cursor, limit; authenticated | 200 đơn của chính user |
| GET `/orders/{order_id}` | authenticated | 200 OrderView hoặc 404 kể cả thuộc người khác |

Login chỉ merge anonymous → user đã xác thực. Nếu đã login cùng user thì re-auth/rotate phiên mà không merge lại; nếu khác user thì trả 409 `ACCOUNT_SWITCH_REQUIRES_LOGOUT` để thực hiện logout trước. Không gộp lịch sử hai tài khoản.

ArticleCard gồm `article_id`, `title`, `image_url` nullable, `price` nullable, `price_kind=FROM` khi có giá, `availability`, `purchasable`. ArticleDetail thêm description, attributes và danh sách SKU với giá/availability từng SKU. Recommendation item dùng ArticleCard cùng position và explanation_code; ảnh thiếu dùng placeholder do frontend sở hữu.

CartView gồm `cart_id`, `revision`, lines `{sku_id, article_id, title, quantity, unit_price, line_total, purchasable}`, `total`, `currency`, `profile_token`, `quote_token`, `quote_expires_at`. Một cart dùng một currency; SKU khác currency bị từ chối. Cart có line thiếu giá thì line_total/total có thể null và không cấp quote dùng checkout.

`quote_token` là token opaque được server ký, ràng buộc owner, cart ID/revision, SKU/quantity/price fingerprint và hạn dùng đề xuất 10 phút. Server xác minh chữ ký/owner/expiry rồi đối chiếu với giá hiện tại khi POST order; không dùng total do frontend khai. Giá đổi trả `PRICE_CHANGED`, quote hết hạn trả `QUOTE_EXPIRED`, khách tải cart và xác nhận lại. Việc tạo quote không giữ chỗ tồn kho hoặc cố định giá đến checkout. Sau login/merge phải lấy quote mới.

OrderView gồm `order_id`, `status`, `mode`, `lines`, `total`, `created_at`. V0.1 chưa có endpoint frontend đánh dấu PAID; payment chỉ được xác nhận bởi backend qua callback đã xác minh. Xác nhận demo là use case riêng trong môi trường demo, tạo nguồn demo và không dùng để khẳng định purchase thật.

Catalog pagination dùng cursor opaque có thứ tự ổn định `(article_id)` và revision + filter fingerprint; catalog thay đổi giữa trang trả 409 `CURSOR_EXPIRED` để tải lại. Order/wishlist dùng `(created_at, id)` hoặc `(created_at, article_id)`; cursor không được đổi filter/owner. Không nhận sort field tùy ý.

## DTO event

```json
{
  "event_id": "10000000-0000-4000-8000-000000000001",
  "event_type": "click",
  "article_id": "0108775015",
  "occurred_at": "2026-10-21T03:00:00Z",
  "recommendation_id": "20000000-0000-4000-8000-000000000001",
  "position": 1
}
```

`event_type` chỉ nhận `view`, `click`, `impression`. `recommendation_id` và `position` cùng có hoặc cùng vắng; impression từ khu vực đề xuất bắt buộc cả hai. V1 chỉ thu impression có attribution này; impression listing thường là mở rộng. `position` là số nguyên bắt đầu 1 và phải khớp delivery/item thuộc session hiện tại. Click/view truy cập trực tiếp được phép vắng cả hai.

Wishlist/add-to-cart/purchase được backend sinh sau mutation tương ứng; frontend không được gửi chúng qua `/events`. Purchase cho từng order line có khóa dedup theo order line + loại sự kiện, không theo lần client bấm nút. Java đặt `received_at` và `source` từ môi trường/producer tin cậy. V1 chỉ nhận timestamp đến mili giây; tương lai vượt 5 phút bị từ chối, event cũ hơn 24 giờ được giữ log với `logged_only_late`. Các giới hạn là cấu hình đề xuất.

```json
{
  "request_id": "30000000-0000-4000-8000-000000000001",
  "event_id": "10000000-0000-4000-8000-000000000001",
  "status": "accepted",
  "application_status": "applied",
  "profile_token": {
    "profile_id": "40000000-0000-4000-8000-000000000001",
    "profile_revision": "8",
    "session_id": "50000000-0000-4000-8000-000000000001",
    "session_revision": "3"
  }
}
```

`status` gồm accepted/duplicate; request bị từ chối dùng Problem Details, không trả success kèm rejected. Duplicate trả lại token của lần commit gốc và trạng thái áp dụng gốc; client đang có token mới hơn không được hạ revision. Payload khác cùng event_id trả 409 `EVENT_ID_CONFLICT`. Dedup fingerprint gồm subject/session, loại, article, occurred_at và attribution sau chuẩn hóa timestamp; không gồm request_id/received_at.

## DTO recommendation

```json
{
  "limit": 12,
  "placement": "home",
  "context": {},
  "minimum_profile_token": {
    "profile_id": "40000000-0000-4000-8000-000000000001",
    "profile_revision": "8",
    "session_id": "50000000-0000-4000-8000-000000000001",
    "session_revision": "3"
  }
}
```

`limit` mặc định 12, hợp lệ 1..50. `placement`: home/product_detail/cart. Context v1 chỉ có `anchor_article_id` cho product_detail (bắt buộc và phải tồn tại); các placement khác dùng object rỗng. Chủ thể, lịch sử, thời tiết, user vector hoặc trọng số không nhận từ frontend. Nếu có minimum token, server phải dùng cùng profile/session với hai revision >= minimum; vắng token thì dùng snapshot mới nhất tại thời điểm đọc.

```json
{
  "request_id": "30000000-0000-4000-8000-000000000002",
  "recommendation_id": "20000000-0000-4000-8000-000000000002",
  "items": [
    {
      "article_id": "0108775015",
      "position": 1,
      "title": "Áo mẫu",
      "image_url": null,
      "price": null,
      "availability": "UNKNOWN",
      "purchasable": false,
      "explanation_code": "RELATED_TO_RECENT_INTEREST"
    }
  ],
  "meta": {
    "profile_token": {
      "profile_id": "40000000-0000-4000-8000-000000000001",
      "profile_revision": "8",
      "session_id": "50000000-0000-4000-8000-000000000001",
      "session_revision": "3"
    },
    "mode": "DEMO",
    "state": "FIRST_INTERACTIONS",
    "personalization_applied": true,
    "status": "degraded",
    "used_fallback": false,
    "reasons": ["INSUFFICIENT_ELIGIBLE_ITEMS"],
    "policy_version": "hybrid-demo-v1",
    "model_versions": {"content": "content-demo-v1", "popularity": "pop-demo-v1"},
    "catalog_revision": "7",
    "returned_count": 1
  }
}
```

Ví dụ cố ý chỉ có một item trong catalog fixture nhỏ; không phải kết quả model đã chạy. `status`: ok/degraded/empty. `state`: COLD_START/FIRST_INTERACTIONS/ESTABLISHED_PREFERENCES/SEQUENTIAL_READY; Java fallback hoàn toàn dùng null. State chỉ được chuyển tiếp từ model hợp lệ; không suy state từ số click tại frontend. `personalization_applied=false` khi chỉ dùng Popularity/curated, kể cả token hồ sơ mới đã được đọc.

`model_versions` chỉ gồm nguồn thực sự đóng góp vào kết quả cuối. `policy_version` null khi fallback hoàn toàn tại Java; thêm `fallback_version` vào meta khi dùng release fallback tại Java. `used_fallback` phản ánh đường dự phòng ở model hoặc Java; Popularity chạy bình thường cho cold-start không tự tính là fallback. Khi lọc mất toàn bộ item cá nhân hóa, Java đặt personalization_applied=false dù snapshot trước đó phù hợp cho cá nhân hóa. Response ngắn/empty phải có reasons; frontend hiển thị trạng thái phù hợp, không tự thêm item giả.

## Lỗi và retry

```json
{
  "type": "urn:fashion:problem:profile-token-mismatch",
  "title": "Profile token không thuộc phiên hiện tại",
  "status": 409,
  "detail": "Tải lại thông tin session trước khi yêu cầu đề xuất.",
  "code": "PROFILE_TOKEN_MISMATCH",
  "request_id": "30000000-0000-4000-8000-000000000003",
  "retryable": false
}
```

| Status | Code tiêu biểu | Frontend cần làm |
| --- | --- | --- |
| 400 | MALFORMED_REQUEST | Sửa JSON/kiểu dữ liệu |
| 401 | SESSION_EXPIRED / AUTHENTICATION_REQUIRED | Bootstrap hoặc login; không tiếp tục dùng token/cache cũ |
| 403 | CSRF_INVALID / FORBIDDEN | Dừng mutation, cập nhật session/CSRF theo luồng được phép |
| 404 | RESOURCE_NOT_FOUND | Xử lý resource không khả dụng; không tiết lộ owner khác |
| 409 | EVENT_ID_CONFLICT / IDEMPOTENCY_CONFLICT / PROFILE_TOKEN_MISMATCH / CURSOR_EXPIRED / PRICE_CHANGED / STOCK_CHANGED / QUOTE_EXPIRED / ACCOUNT_SWITCH_REQUIRES_LOGOUT | Đồng bộ lại trạng thái; không retry mù |
| 412 | CART_REVISION_MISMATCH | GET cart mới và cho khách xác nhận thao tác lại |
| 422 | INVALID_EVENT_TIME / INVALID_ATTRIBUTION / INVALID_LIMIT / INVALID_QUANTITY | Sửa giá trị hoặc liên kết attribution |
| 429 | RATE_LIMITED | Theo Retry-After, tránh phát lại vòng lặp |
| 503 | PROFILE_NOT_READY / CATALOG_UNAVAILABLE / DELIVERY_STORE_UNAVAILABLE / SERVICE_UNAVAILABLE | Retry có giới hạn nếu retryable; giữ event_id/idempotency key cũ |

`PROFILE_NOT_READY` dùng khi minimum cùng phạm vi nhưng revision chưa đạt trong budget. Không âm thầm trả đề xuất từ hồ sơ cũ hoặc fallback để bỏ qua yêu cầu minimum. Với cart/order, request retry cùng idempotency key và payload trả kết quả gốc trước khi kiểm tra lại If-Match; key khác mới kiểm tra ETag hiện hành. Key TTL đề xuất 24 giờ; sau TTL frontend phải kiểm tra resource thay vì tự retry POST order.

## Quy tắc phía giao diện

- Sau event accepted/duplicate, giữ token lớn nhất trong cùng profile/session; gửi nó vào request recommendation kế tiếp.
- Gắn số thứ tự request tại UI; bỏ response đến muộn của request cũ, kể cả cùng profile token nhưng khác placement/context.
- Login/logout hủy request đang chờ, xóa dữ liệu/cache theo user cũ, thay session/token/CSRF, rồi tải lại.
- Impression chỉ phát khi item thực sự hiển thị; v0.1 đề xuất ít nhất 50% card trong viewport liên tục 1 giây, một lần cho mỗi recommendation_id + position. Tiêu chí này cần dùng thống nhất trong demo/đo đạc.
- Retry HTTP event dùng cùng event_id. Lần hiển thị/click mới có event_id mới. Frontend không phát add_to_cart/wishlist/purchase lần nữa sau API nghiệp vụ thành công.
- Không hiển thị trace kỹ thuật hoặc state nội bộ làm thông điệp mua hàng. Dùng explanation_code được allowlist để ánh xạ văn bản phù hợp.

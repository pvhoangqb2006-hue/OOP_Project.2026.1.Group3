# Quy tắc kỹ thuật và kế hoạch nghiệm thu

Đây là tiêu chí kiểm chứng cho implementation tương lai. Không mục nào trong tài liệu được coi là đã pass khi chưa có code, môi trường và kết quả đo.

## Quy tắc thống nhất giữa các bên

| Quy tắc | Frontend | Backend/database | Model service |
| --- | --- | --- | --- |
| Danh tính | Cookie và CSRF, không tự khai user | Resolve owner và kiểm tra resource ownership | Nhận profile ID từ Java tin cậy |
| ID sản phẩm | Giữ article ID dạng chuỗi | Catalog PK text, SKU riêng | Mapping giữ ID gốc, không trả array index |
| Thời gian | Gửi event time, không sửa thành server time | Lưu cả occurred/received, kiểm tra lệch/trễ | Dùng precision/cửa sổ đúng, không giả thứ tự |
| Tiền | Render decimal string/currency | Tính toán chính xác, giá server là gốc | Không sở hữu giá hoặc total |
| Hồ sơ | Giữ token đúng session, không hạ version | Atomic event/projection/revision, snapshot nhất quán | Echo token và schema thực dùng |
| Catalog | Chỉ hiển thị/purchasable theo Java | Chủ sở hữu metadata và eligibility cuối | Đồng bộ catalog revision, trả candidate ID |
| Retry | Cùng event_id/key cho cùng thao tác | Unique constraint + hash + original receipt | Inference không có tác động nghiệp vụ |
| Nguồn dữ liệu | Không tự đặt live/demo | Producer/mode do server xác định | Không trộn synthetic vào bằng chứng live |
| Phiên bản | Chịu được field response bổ sung | `/api/v1`, hợp đồng versioned | Release/schema/policy version minh bạch |

## Security gắn với nghiệp vụ

- Mọi truy cập cart/wishlist/order/profile kiểm tra chủ thể; ID khó đoán không thay authorization. Resource của user khác trả 404 khi cần tránh lộ tồn tại.
- Tách public browser API và internal API; khóa endpoint debug/trace/capabilities khỏi browser. Service credential không nằm trong frontend bundle hoặc log.
- Request body có giới hạn; limit/candidate_limit/event time/context được allowlist. Không nhận field `price`, `role`, `source`, `user_id`, `model_version` do frontend gửi để ghi đè server.
- Cookie/CSRF/origin theo hợp đồng frontend. Login/logout rotate session và xóa quyền dùng token cũ; rate limit riêng cho login, event và recommendation, mức cụ thể được chốt theo phép đo.
- Không ghi credential, raw profile, email hoặc toàn bộ request body vào log mặc định. Correlation ID dùng để tra trace có kiểm soát quyền; user IDs không làm nhãn metric có cardinality lớn.
- Database dùng quyền theo vai trò; Python không có credential database nghiệp vụ. SQL qua parameter binding/ORM; migration chạy bằng role riêng có quyền DDL.
- Link ảnh và explanation được validate/allowlist; response model là dữ liệu chưa được Java tin cậy, không phải HTML để render trực tiếp.

## Contract-first và thay đổi phiên bản

Trước code controller, chuyển bản thiết kế đã thống nhất thành OpenAPI 3.1.1 cho browser API và inference API, cùng schema profile/artifact. OpenAPI mô tả schema/endpoint; các quy tắc transaction, ownership, dedup và timing vẫn cần đặc tả hành vi và test.

Frontend nhận mock server/fixture sinh theo cùng contract. Java dùng DTO adapter và Python kiểm tra request/response theo schema đó. CI kiểm tra ví dụ JSON và breaking changes, không chỉ build thành công.

Thêm field optional response có thể giữ v1 nếu consumer bỏ qua field lạ. Đổi ý nghĩa trường, đơn vị, cấu trúc token, required field hoặc enum mà consumer chưa xử lý cần version/migration phối hợp. Request strict không đồng nghĩa được phép thêm field mới rồi gửi tới server cũ; triển khai backend hỗ trợ trước rồi mới bật producer gửi field.

Database migration dùng expand/backfill/contract. Model release được kiểm tra compatibility độc lập với deployment Java; không sửa file artifact đang active tại chỗ.

## Observability

Một request có request_id; một danh sách cuối có recommendation_id; một event có event_id. Log theo bước: identity resolution, profile snapshot, model request, eligibility/hydration, fallback, delivery persistence. Trace nội bộ lưu snapshot token, catalog revisions, model release/policy versions và số item trước/sau lọc.

Metric tối thiểu:

- Event: accepted/duplicate/conflict/rejected/logged_only_late; commit latency; projection failures.
- Recommendation: request p50/p95/p99, model latency, hydration latency, error/timeout/fallback/degraded rate, empty/short-list rate.
- Correctness: token mismatch, attribution mismatch, unknown article from model, catalog mismatch; số session bị từ chối sau logout.
- Runtime: DB pool wait, transaction duration, lock conflict, model concurrency, queue length nếu có; kích thước profile và số lần truncation.

Đo event-to-recommendation từ lúc Java nhận event đến response đầu tiên đáp ứng token của event; báo riêng phần client scheduling nếu đo end-to-end UI. Không báo latency thấp bằng cách bỏ qua event mới.

## Budget thử nghiệm v0.1

| Chỉ tiêu / cấu hình | Giá trị đề xuất, chưa đo |
| --- | --- |
| Event ACK p95 | <= 150 ms |
| Recommendation Java p95 | <= 800 ms, gồm đọc profile, model, hydrate và delivery |
| Event → response dùng token mới p95 | <= 1.000 ms trong replay ngay sau ACK |
| Recommendation deadline | 1.000 ms |
| Model HTTP timeout / compute budget | 700 ms total / tối đa 600 ms |
| Model connect timeout | 100 ms, nằm trong total timeout |
| Tải demo đầu tiên | 10 session đồng thời, tổng 5 recommendation request/s và 10 event/s |
| Catalog benchmark local đầu | Tối đa 5.000 article đã chọn trước, model release ghi rõ |

Warmup đề xuất 1 phút, đo 5 phút, lặp 3 lần cùng kịch bản/seed. Ghi CPU/RAM, OS, Java/Python versions, database, artifact size, network topology và tỷ lệ fallback. Thử thêm model chậm/lỗi riêng; không gộp thành số đo healthy. Nếu không đạt, báo bottleneck và điều chỉnh có version; không tuyên bố đã đạt real-time chỉ vì có API.

## Ma trận nghiệm thu hành vi

| ID | Tình huống | Kết quả cần kiểm chứng |
| --- | --- | --- |
| C01 | User mới, profile rỗng | Popularity/curated hợp lệ; không giả cá nhân hóa; nguồn rõ |
| C02 | Click vào nhóm A trên fixture có quan hệ biết trước | Token tăng; Content thực tham gia; item nhóm A tăng ưu tiên theo kỳ vọng fixture |
| C03 | Retry cùng event 2 lần và gửi đồng thời | Một event/một lần cập nhật; duplicate trả original receipt |
| C04 | Cùng event_id, payload khác | 409; không sửa dữ liệu gốc |
| C05 | Hai event khác nhau cùng profile đồng thời | Không lost update; token phản ánh cả hai khi đọc sau commit |
| C06 | Query ngay sau event ACK với minimum token | Snapshot đạt cả hai revision; không trả cache cũ |
| C07 | Token khác profile/session hoặc revision chưa đạt | 409 mismatch hoặc 503 not-ready; không fallback để bỏ qua freshness |
| C08 | Hai user/phiên độc lập | Không lẫn cart, history, cache, delivery hoặc model input |
| C09 | Login merge, lặp request và event đang bay | Union theo event_id; không double-count; session cũ bị đóng |
| C10 | Logout rồi user khác sử dụng browser | Profile/session mới sạch; UI loại response đang bay của user cũ |
| C11 | Event trễ, tương lai, cùng thời điểm | Admission đúng; không giả thứ tự hoặc đặt event trễ thành mới nhất |
| C12 | Frontend tự gửi purchase/source/user_id | Bị từ chối; không có tín hiệu mua giả |
| C13 | Cart retry cùng key và stale If-Match | Retry gốc trả original result; mutation mới với revision cũ trả 412 |
| C14 | Wishlist thêm lại / cart quantity không tăng | Không tăng preference lần nữa |
| C15 | Payment callback lặp hoặc khi session đã hết hạn | Một purchase/order line, gắn profile đúng; không cần session sống |
| C16 | Python timeout/not-ready/auth failure | Fallback đúng deadline, degraded + lý do, catalog/cart vẫn dùng được |
| C17 | Python trả duplicate ID, token sai, version sai, NaN | Protocol failure; không chuyển nguyên kết quả lỗi lên UI |
| C18 | Model trả ID không có, item inactive hoặc stock thay đổi | Java lọc; không duplicate; danh sách ngắn có lý do |
| C19 | DB/catalog/delivery store lỗi | 503; không bịa item hoặc recommendation_id chưa lưu |
| C20 | Đảo thứ tự response mạng tại UI | Chỉ request mới nhất đúng context/session được render |
| C21 | Card chưa hiển thị / chỉ trả về từ API | Chưa có impression; card hiển thị đúng tiêu chí mới ghi |
| C22 | Truy cập order/delivery/session của người khác | Không lộ dữ liệu, attribution bị từ chối |
| C23 | Giá thay đổi giữa xem cart và đặt đơn | PRICE_CHANGED, khách xem lại; tổng order tính từ server |
| C24 | Không có size/price/stock từ H&M | Demo biểu diễn UNKNOWN/null, không bịa khả năng mua |
| C25 | Rollback model release | Artifact/policy/mapping đồng bộ, API frontend không phải sửa |
| C26 | CF/Sequential chưa có hoặc không hỗ trợ user | source_status đúng; không báo hoàn tất trạng thái 3–4 |
| C27 | History vượt giới hạn và event trùng ở hai view | Truncation minh bạch; Python không cộng event hai lần |
| C28 | Login user B khi session đang thuộc user A | 409 yêu cầu logout; không merge lịch sử/cart của hai tài khoản |

## Loại kiểm tra khi bắt đầu implementation

- Domain unit tests: bất biến có ý nghĩa như quantity, state transitions, event admission, merge union và token comparison.
- PostgreSQL integration tests: unique constraints, concurrency, rollback event/projection, snapshot consistency, ownership và idempotency. Không thay toàn bộ bằng in-memory DB khi kiểm tra ngữ nghĩa khóa/isolation.
- Consumer/provider contract tests: browser ↔ Java và Java ↔ Python, gồm JSON mẫu, error mapping và version mismatch.
- End-to-end fixture: người mới → click → đổi ý định → login/logout; có kỳ vọng ranking kiểm chứng được. Stub chỉ xác minh wire contract; nghiệm thu model dùng artifact thực.
- Failure/latency tests: timeout, malformed response, DB lỗi và tải đã đăng ký. Chạy benchmark chất lượng H&M riêng theo protocol đã có.

## Các lát cắt triển khai đề xuất

1. Chốt hợp đồng và tham số còn mở; tạo OpenAPI/schema và fixture dùng chung. Xác minh các bên hiểu cùng ID/token/event semantics.
2. Session + catalog read + database tối thiểu; chứng minh ownership, article ID và demo availability đúng.
3. Event store + profile sync; kiểm tra dedup/concurrency/login/logout và read-after-event trước khi có model.
4. Recommendation use case + HTTP/stub adapter + delivery/impression; kiểm tra contract và failure paths.
5. Tích hợp Popularity + Content thực; kiểm chứng thay đổi theo click và đo latency theo budget.
6. Cart/wishlist/order demo với event backend; sau đó CF/Sequential và đánh giá các trạng thái tiếp theo.

Mỗi lát cắt có báo cáo code đã làm, kiểm tra đã chạy và điều chưa chứng minh. Không triển khai đồng thời toàn bộ các module chỉ vì bản thiết kế đã liệt kê chúng.

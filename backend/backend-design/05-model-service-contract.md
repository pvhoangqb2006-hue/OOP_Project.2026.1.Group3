# Hợp đồng Java ↔ Python Recommendation Service

## Ranh giới và vận chuyển

API nội bộ `POST /internal/v1/recommendations:rank`, JSON qua HTTP trong local và HTTPS khi qua mạng không tin cậy. Chỉ backend được gọi bằng service credential từ cấu hình bảo mật. Không gửi cookie browser, email, địa chỉ hoặc mật khẩu sang Python. Subject là profile ID nội bộ không chứa thông tin trực tiếp; vẫn coi là dữ liệu cần kiểm soát truy cập.

Python không mở connection tới database nghiệp vụ. Java gửi snapshot ngữ nghĩa đủ cho inference. Model có mapping riêng; profile mới không được giả là khách đã biết trong H&M. Python dùng nhánh hỗ trợ new-user hoặc báo unavailable và chuyển nguồn phù hợp.

Java gọi một endpoint Hybrid; không tự gọi từng endpoint Content/CF/Sequential và không kết hợp score ML. Khi thêm nhánh model, hợp đồng frontend vẫn giữ nguyên nếu không đổi ý nghĩa output.

## Request schema v1

| Trường | Kiểu / quy tắc |
| --- | --- |
| schema_version | Chuỗi cố định `recommendation-inference.v1` |
| request_id | UUID correlation của request Java; không dùng làm event_id |
| profile_token | Cùng kiểu 4 trường trong frontend contract; Python phải echo nguyên giá trị |
| profile_schema_version | Chuỗi `behavior-profile.v1`; mismatch phải từ chối rõ |
| profile | Object gồm session_events, recent_purchases, article_summaries, truncation |
| context | placement, anchor_article_id nếu cần, mode DEMO/LIVE; thời gian request do Java cấp |
| requested_at | UTC RFC 3339; cơ sở tính độ gần trong request |
| catalog_revision | Chuỗi số của catalog snapshot Java |
| eligibility_policy_version | Chuỗi cấu hình filter, ban đầu `catalog-eligibility.v1` |
| limit | Số item frontend cần, 1..50 |
| candidate_limit | Số item Java muốn nhận để lọc cuối; v0.1 `min(5 × limit, 250)` |
| budget_ms | Thời gian service được dùng, v0.1 đề xuất 600 ms; không phải cam kết đạt |

Java adapter kiểm tra kích thước serialized body tối đa 256 KiB theo đề xuất. Nếu vượt giới hạn, giảm các danh sách theo thứ tự ưu tiên quy định dưới đây và đánh dấu truncation; không tùy ý cắt JSON. Giới hạn này phải được kiểm tra trên catalog/profile thật trước khóa cấu hình.

### Profile và ngữ nghĩa

| Trường trong profile | Nội dung / giới hạn đề xuất |
| --- | --- |
| session_events | Tối đa 100 event đã áp dụng, trong 24 giờ và thuộc session hiện hành hoặc được chuyển khi login; event_id, article_id, event_type, occurred_at, source |
| recent_purchases | Tối đa 100 line mua, trong 365 ngày; event_id, article_id, quantity, time_precision, purchased_at hoặc purchase_date, source |
| article_summaries | Tối đa 100 article theo last_positive_at giảm dần rồi article_id; article_id, counts_by_type, last_times_by_type, purchase_day_count |
| truncation | Boolean cho mỗi collection, số item trước/sau cắt, cửa sổ quan sát và selection_policy_version |

Summary và recent_purchases v1 dùng cửa sổ 365 ngày lịch UTC kể cả ngày requested_at: từ 00:00 của ngày D-364 đến requested_at, cộng tolerance clock skew đã chấp nhận cho browser event. Summary lấy từ bucket ngày, count là số event hợp lệ duy nhất, purchase quantity lưu riêng, purchase_day_count đếm ngày mua khác nhau. `impression` chỉ phục vụ exposure, không tăng positive interest count; counts/last-times tách theo loại. Lịch sử wishlist/add_to_cart là hành động đã xảy ra, không đại diện chính xác membership/quantity hiện tại. Cần trạng thái cart hiện tại thì bổ sung contract field và reader có owner rõ, không suy từ count lịch sử.

Model event types v1: impression/view/click/wishlist/add_to_cart/purchase. Sources: hm_purchase/demo_manual/synthetic/live; hm_purchase chỉ xuất hiện qua adapter nghiên cứu có mapping được khai báo. Các count bằng 0 có thể bỏ key và được hiểu là 0; last_times thiếu key là chưa quan sát, không phải thời gian epoch. Với occurred_at hơi vượt requested_at trong tolerance, độ gần nhỏ nhất là 0 và trace ghi clock skew; không sửa timestamp gốc.

Session và recent purchase có thể cùng chứa event mua; Python hợp nhất theo event_id trước tính feature để không nhân đôi. Profile summary là view tổng hợp của cùng dữ liệu, không được coi như event độc lập để cộng count lần nữa. Feature transform phải mô tả sử dụng từng view.

Session_events được chọn mới nhất bằng occurred_at, rồi serialize theo thời gian tăng dần. Event đồng thời có thể sắp ID để tái lập, nhưng không coi thứ tự ID là hành vi đã quan sát. Purchase H&M có `time_precision=day`, `purchase_date`; không tạo purchased_at giả. Event browser thật/demo có `time_precision=millisecond` khi đưa vào purchase/historical adapter phù hợp. Runtime v1 không tự import lịch sử H&M vào profile web.

Khi cần giảm payload, bỏ article summary cũ nhất trước, rồi purchase cũ nhất, cuối cùng session event cũ nhất; giữ field truncation chính xác. Python phải xử lý lịch sử bị giới hạn như dữ liệu thiếu; không giả rằng đây là toàn bộ lịch sử. Tăng cửa sổ/giới hạn hoặc đổi phép tổng hợp cần version và phép đo mới.

### Ví dụ request rút gọn về dữ liệu, đầy đủ trường cấp cao

```json
{
  "schema_version": "recommendation-inference.v1",
  "request_id": "30000000-0000-4000-8000-000000000002",
  "profile_token": {
    "profile_id": "40000000-0000-4000-8000-000000000001",
    "profile_revision": "8",
    "session_id": "50000000-0000-4000-8000-000000000001",
    "session_revision": "3"
  },
  "profile_schema_version": "behavior-profile.v1",
  "profile": {
    "session_events": [
      {
        "event_id": "10000000-0000-4000-8000-000000000001",
        "article_id": "0108775015",
        "event_type": "click",
        "occurred_at": "2026-10-21T03:00:00Z",
        "source": "demo_manual"
      }
    ],
    "recent_purchases": [],
    "article_summaries": [
      {
        "article_id": "0108775015",
        "counts_by_type": {"click": 1},
        "last_times_by_type": {"click": "2026-10-21T03:00:00Z"},
        "purchase_day_count": 0
      }
    ],
    "truncation": {
      "session_events": {"truncated": false, "before": 1, "after": 1, "window_days": 1},
      "recent_purchases": {"truncated": false, "before": 0, "after": 0, "window_days": 365},
      "article_summaries": {"truncated": false, "before": 1, "after": 1, "window_days": 365},
      "selection_policy_version": "profile-selection.v1"
    }
  },
  "context": {"placement": "home", "mode": "DEMO"},
  "requested_at": "2026-10-21T03:00:01Z",
  "catalog_revision": "7",
  "eligibility_policy_version": "catalog-eligibility.v1",
  "limit": 12,
  "candidate_limit": 60,
  "budget_ms": 600
}
```

Ví dụ cho contract shape; token và số lượng không biểu diễn một lịch sử thực đã được kiểm chứng. Fixture triển khai phải có summary và revision khớp các event được tạo.

## Response schema v1

| Trường | Ý nghĩa |
| --- | --- |
| schema_version, request_id, profile_token | Echo đúng version/request/token, sai là protocol failure |
| catalog_revision, profile_schema_version, eligibility_policy_version | Version thực sự đã sử dụng; phải khớp request v1 |
| release_version | Release bất biến được pin cho toàn bộ request |
| policy_version | Cấu hình Hybrid thực sự dùng |
| model_versions | Map nguồn → version artifact đã nạp |
| state | Một trong bốn enum ở frontend contract, phản ánh cả dữ liệu và nguồn khả dụng |
| candidates | Ordered array unique article_id, rank liên tục từ 1, contributions, explanation_code |
| source_status | Map nguồn → available/unavailable/timeout/error, kèm reason khi không available |
| used_fallback | Boolean: model có thay nguồn lỗi/thiếu hoặc bổ sung ứng viên bằng đường dự phòng; Popularity được chọn bình thường cho cold-start không tự tính là fallback |
| status, reasons | ok/degraded/empty và mã lý do; không giấu nguồn lỗi |

Mỗi candidate gồm `article_id`, `rank`, `contributions` là array `{source, model_version}` của các nguồn thực sự ảnh hưởng ranking, và `explanation_code` allowlist. Score là field optional số hữu hạn phục vụ debug; không dùng để Java cộng lại giữa các nguồn. Không gửi giá, tên khách, thông tin order hoặc lời giải thích tự do để render HTML.

Allowlist explanation v1: `POPULAR`, `RELATED_TO_RECENT_INTEREST`, `BASED_ON_HISTORY`, `NEXT_PURCHASE_PATTERN`, `FEATURED`. Khi nhiều nguồn cùng đóng góp, Python chọn một code phù hợp có bằng chứng. Frontend chỉ nhận code sau Java validation.

`model_versions` response model có thể gồm nguồn đã chạy nhưng item bị Java lọc hết. Java lưu toàn bộ trong trace nội bộ, đồng thời tính lại map nguồn thực sự đóng góp trong response frontend từ contributions của các item được giữ. `state` mô tả quyết định của model; `personalization_applied` ở frontend dựa item cuối còn Content/CF/Sequential hay không.

Python pin một release ở đầu request, gồm model/mapping/preprocessing/policy đồng bộ; không thay artifact giữa các nguồn trong cùng request. Trạng thái SEQUENTIAL_READY đòi hỏi nhánh Sequential thực tham gia; model lỗi/không hỗ trợ phải giảm nguồn và ghi lý do, không dùng label để che thiếu implementation.

## Java xử lý response

1. Kiểm tra schema, correlation, token echo, version, số lượng <= candidate_limit, ID chuỗi, rank, duplicate và contributions hợp lệ. Malformed/duplicate/score NaN khiến toàn response model bị coi là `MODEL_PROTOCOL_ERROR` và dùng fallback có trace.
2. Hydrate catalog và eligibility hiện hành theo một snapshot ngắn. ID chưa có hoặc article đã inactive bị loại và ghi lý do; thứ tự tương đối các item hợp lệ được giữ.
3. Giữ tối đa limit. Nếu thiếu, lấy fallback khác ID rồi lọc cùng eligibility; không lặp lại gọi Python vô hạn để lấp K. `used_fallback` frontend là OR của cờ model và việc Java dùng đường dự phòng; trace tách rõ model fallback và backend fallback. `fallback_version` frontend chỉ bắt buộc khi Java dùng release fallback riêng, còn fallback trong model được truy vết qua release/policy/model_versions.
4. Tính lại position 1..N, nguồn đóng góp, personalization_applied và các version công khai. Lưu delivery cuối cùng để attribution.
5. Nếu catalog/database không xác định được tính hợp lệ hoặc không lưu delivery được, trả 503. Nếu catalog hợp lệ nhưng hết item, trả 200 empty với reasons.

Khi catalog đổi trong lúc inference, lưu cả revision đầu vào và revision khi lọc cuối. Đánh dấu `CATALOG_CHANGED_DURING_INFERENCE` và degraded, chỉ hiển thị các item hợp lệ ở snapshot cuối; không hứa giữ tồn kho đến checkout.

## Lỗi, budget và fallback

Python trả Problem Details cho lỗi toàn request: 409 `CATALOG_VERSION_MISMATCH`, 422 `UNSUPPORTED_PROFILE_SCHEMA`/`INVALID_INPUT`, 503 `MODEL_NOT_READY`/`DEADLINE_EXCEEDED`; 401/403 cho service auth sai. Java không chuyển service credential failure thành lỗi login khách mà ghi operational error và fallback nếu có.

Đề xuất v0.1: model connect timeout 100 ms, total HTTP timeout 700 ms (bao gồm connect), Python compute budget tối đa 600 ms và không vượt thời gian còn lại. Deadline recommendation Java 1.000 ms. Không tự retry inference trong cùng request v1. Tách thread pool/bulkhead có giới hạn; circuit breaker có thể bổ sung để ngừng gọi service đang lỗi liên tiếp.

Fallback theo thứ tự: release Popularity đã kiểm tra và nạp sẵn tại Java → danh sách curated từ catalog → empty có lý do. Các danh sách phải qua eligibility hiện hành. Popularity H&M ghi rõ cutoff; curated ghi source=curated, không gán model_version giả. Nếu release fallback theo catalog cũ, được lọc theo ID live và ghi `FALLBACK_STALE_CATALOG`; không khẳng định đó là xu hướng hiện tại.

Fallback hoàn toàn tại Java: state=null, personalization_applied=false, policy_version=null, model_versions chỉ chứa popularity nếu thực dùng, fallback_version bắt buộc, status=degraded hoặc empty. Fallback không cho phép vượt qua minimum_profile_token chưa thỏa hoặc DB lỗi.

## Artifact và vòng đời release

ML bàn giao manifest gồm release_version, schema version hỗ trợ, profile schema, catalog revision/hash, training cutoff, mapping ID, preprocessing version, policy version, danh sách file/hash, dependency/runtime requirements và báo cáo đánh giá. Artifact có thể gồm trọng số, vector/index, popularity và config. Không chỉ bàn giao một file trọng số thiếu mapping.

Quy trình: export → kiểm tra hash/schema → nạp và warmup ở instance thử nghiệm → contract/smoke tests → chuyển instance/release phục vụ → giữ bản cũ để rollback. V1 có thể rolling restart đơn giản; không bắt buộc hot reload. Không tự kích hoạt bản mới chỉ vì training hoàn tất. Snapshot test H&M không được đưa vào train/tuning.

Endpoint nội bộ `GET /internal/v1/capabilities` đề xuất trả schema/profile/catalog/release versions và nguồn đã sẵn sàng. Đây là thông tin cấu hình; mỗi inference response vẫn phải xác nhận version thực dùng.

## Mở rộng dự đoán tương lai

Response v1 là ranking sản phẩm phù hợp để quan tâm/mua tiếp, không phải xác suất mua đã hiệu chỉnh. Nếu cần dự đoán có horizon như 7/30 ngày hoặc probability, tạo contract mục tiêu riêng (`objective`, `horizon`, định nghĩa nhãn, calibration và metrics). Không đổi score xếp hạng thành phần trăm mua trên UI.

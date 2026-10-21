# Kiến trúc và ranh giới trách nhiệm

## Kiểu kiến trúc

Một ứng dụng Spring Boot với các ranh giới nghiệp vụ rõ. Domain, application, API và infrastructure mô tả trách nhiệm; giai đoạn đầu không tạo một cây thư mục riêng cho mỗi vai trò trong từng module. Domain giữ quy tắc nghiệp vụ, tránh phụ thuộc Spring, JPA hoặc HTTP khi không cần thiết. Python Recommendation Service là tiến trình độc lập; training là job độc lập với cả hai service.

```mermaid
flowchart LR
    FE[Frontend] --> API[Java HTTP API]
    API --> APP[Application use cases]
    APP --> DOM[Domain objects và policies]
    APP --> PORT[Ports]
    PORT --> DBAD[PostgreSQL adapters]
    PORT --> MLAD[HTTP recommendation adapter]
    DBAD --> DB[(PostgreSQL)]
    MLAD --> PY[Python Recommendation Service]
    TRAIN[Training và evaluation] --> ART[Artifact có phiên bản]
    ART --> PY
    DB -. Snapshot export .-> TRAIN
```

## Chủ sở hữu dữ liệu và hành vi

| Phần | Sở hữu | Không quyết định |
| --- | --- | --- |
| Frontend | Trạng thái hiển thị, phát hiện impression, thao tác khách, thứ tự request tại UI | Giá cuối, danh tính được cấp quyền, event purchase, trọng số Hybrid |
| Java identity | Tài khoản, phiên, anonymous identity, chuyển danh tính | Ghép user web với khách H&M bằng suy đoán |
| Java catalog/commerce | Catalog, SKU, giá, availability, cart/wishlist/order | Điểm số model |
| Java behavior/profile | Event bền, chống lặp, lịch sử ngữ nghĩa, summary và revision | Embedding, trọng số sở thích học từ dữ liệu, policy phối hợp model |
| Java recommendation | Snapshot đầu vào, gọi model, lọc cuối, hydration, trace và fallback khi service lỗi | Huấn luyện và cài lại thuật toán Hybrid trong Java |
| Python | Feature transform, candidate generation, Hybrid, trạng thái phục vụ 1–4, model/policy version | Thay giá, ghi đơn hàng, xác thực người dùng web |
| Training | Snapshot xử lý, fit/evaluate, mapping, preprocessing và artifact | Xử lý request người dùng hoặc tự sửa database live |

`Profile` trong Java chứa sự kiện và tổng hợp có nghĩa rõ: số lần xem/mua, thời điểm gần nhất, ngày mua, danh sách SKU/article liên quan. Hệ số suy giảm, embedding, chuẩn hóa feature và ngưỡng chọn model nằm ở Python. Mỗi phép tổng hợp của Java phải có `profile_schema_version` và quy tắc xác định để training tái lập được.

## Module và dependency

| Module | API nội bộ công khai | Được gọi |
| --- | --- | --- |
| `identity` | `IdentityResolver`, `SessionService` | Thư viện giá trị dùng chung; các adapter xác thực |
| `catalog` | `CatalogQuery`, `EligibilityService` | Các repository của catalog |
| `behavior` | `RecordBehaviorUseCase`, `ProfileReader`, `ProfileLinker`, `ProfileLifecycle` | `catalog` qua query; identity context đã được xác minh |
| `cart` | `CartService` | `catalog`, `behavior` |
| `wishlist` | `WishlistService` | `catalog`, `behavior` |
| `order` | `OrderService` | `cart`, `catalog`, `behavior` |
| `recommendation` | `RecommendUseCase`, `DeliveryAttributionService` | `catalog`, `behavior`, port model service |
| `workflow` | `StartSessionUseCase`, `LoginMergeUseCase`, `LogoutUseCase` | `identity`, `behavior`, `cart`, `wishlist` |

HTTP controller xác minh session trước khi gọi use case. Browser event có attribution được kiểm tra qua `DeliveryAttributionService` tại lớp orchestration trước khi vào `RecordBehaviorUseCase`; behavior không gọi ngược recommendation. Workflow điều phối bootstrap/login/logout: gọi ProfileLifecycle để tạo profile và truyền ID vào identity khi tạo session. Identity không tự gọi repository của behavior. Không tạo chu kỳ module.

Shared kernel chỉ chứa ID, `Money`, `Clock`, correlation context và kiểu lỗi cơ sở. Không tạo `CommonService` chứa mọi nghiệp vụ. Module khác không import repository/JPA entity nội bộ của nhau.

## Tổ chức package khi triển khai

```text
backend/src/main/java/group3/
  MainApplication.java
  HelloController.java
```

Source hiện tại dùng một package gốc `group3`; test tương ứng nằm trong `backend/src/test/java/group3/`. Khi bắt đầu nghiệp vụ, tạo `controller`, `service`, `model`, `repository`, `dto` và `config` theo nhu cầu thực tế. Không tạo trước thư mục rỗng hoặc bộ khung `com/...` song song.

Các module trong bảng trên là ranh giới trách nhiệm để chia việc và review, chưa phải thư mục cần tạo ngay. Chỉ chuyển sang chia package theo chức năng khi lượng code thực tế đủ lớn và nhóm thống nhất. Các interface như `RecommendationGateway` vẫn dùng khi cần tách một phụ thuộc bên ngoài; không bắt buộc mỗi class có một interface. Xem [README backend](../README.md) để chạy và phối hợp giữa hai backend developer.

## Transaction và giao tiếp

- Một use case đồng bộ có thể cập nhật nhiều module trong cùng PostgreSQL transaction thông qua interface công khai; ví dụ cart thay đổi và event add-to-cart.
- Không mở database transaction trong lúc chờ Python, dịch vụ thanh toán hoặc mạng ngoài. Đọc snapshot xong, commit, rồi mới gọi mạng.
- Event phục vụ hồ sơ v1 được áp dụng đồng bộ trong transaction ghi event. Những thông báo phụ sau commit không được coi là cơ chế ghi nhận hành vi bảo đảm bền.
- Khi bổ sung publish bất đồng bộ, dùng transactional outbox và consumer chống lặp; không chỉ gọi message broker sau commit rồi bỏ qua lỗi.
- Endpoint health/readiness nội bộ tách khỏi nghiệp vụ; model service lỗi không làm catalog/cart không dùng được, nhưng readiness database của Java phải phản ánh đúng tình trạng.

## Tích hợp catalog và artifact

Java sở hữu catalog revision đơn điệu, cập nhật cùng transaction thay đổi metadata ảnh hưởng recommendation hoặc eligibility. Export snapshot gồm article ID và metadata cùng revision; training/model service tiêu thụ snapshot đó hoặc snapshot H&M được ghi nguồn rõ.

Python công bố catalog revision đang phục vụ. V1 yêu cầu revision bằng snapshot request để suy luận; mismatch dùng fallback tại Java với lý do `CATALOG_VERSION_MISMATCH`. Có thể tối ưu tách version metadata và eligibility trong phiên bản sau. Java vẫn lọc lại availability ngay trước trả kết quả vì catalog có thể đổi trong lúc inference.

Raw H&M không cần nhập toàn bộ vào database giao dịch. Catalog demo có thể là tập con H&M; model chỉ được trả ID trong catalog phục vụ và bộ lọc Java luôn là quyết định cuối.

## Khả năng chạy độc lập

Frontend/backend dùng `StubRecommendationGateway` qua cùng port trong môi trường development, với catalog fixture và dấu `adapter_kind=stub` trong trace development. Adapter thật dùng HTTP. Stub không dùng để nghiệm thu chất lượng hay bốn nhánh Hybrid và không được bật trong cấu hình nghiệm thu model/LIVE.

Phía ML dùng request snapshot mẫu theo hợp đồng và bộ kiểm tra response. Training có môi trường dependency riêng; artifact là đầu ra bàn giao, không copy notebook vào web runtime.

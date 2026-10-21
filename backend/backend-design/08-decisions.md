# Quyết định thiết kế, giả định và điểm còn mở

Ngày: 2026-10-21. Các lựa chọn dưới đây là phương án v0.1 do bản thiết kế đề xuất theo yêu cầu phác thảo backend; chưa đại diện code đã chạy hoặc phê duyệt mọi tham số vận hành.

## Quyết định cơ sở

| ID | Lựa chọn | Lý do / đánh đổi |
| --- | --- | --- |
| B01 | Java Spring Boot dạng modular monolith | Một transaction store, dễ làm từng bước; module boundary cần được kiểm tra để không thành service khổng lồ |
| B02 | Package gốc `group3`, thêm package theo trách nhiệm khi có class thực tế | Giữ controller/service/model/repository/DTO rõ ràng; chưa dựng nhiều tầng cho từng module; interface/adapter bổ sung tại ranh giới cần thiết |
| B03 | PostgreSQL là nguồn dữ liệu bền | Cần transaction, unique constraints, quan hệ và khả năng truy vết; chưa có nhu cầu bắt buộc thêm DB khác |
| B04 | Python service cho toàn bộ Hybrid inference | Hợp hệ sinh thái ML và hướng Java/Python; thêm network hop và failure mode cần đo |
| B05 | Training tách tiến trình/môi trường, giao artifact versioned | Java và frontend không phải chờ training mỗi lần chạy |
| B06 | Event và projection đồng bộ trong v1 | Dễ bảo đảm read-after-event; đánh đổi lock contention, cần đo tải trước mở rộng async |
| B07 | Java giữ profile ngữ nghĩa, Python giữ feature/model policy | Một chủ sở hữu dữ liệu; tránh tính lại công thức ML khác nhau ở Java và Python |
| B08 | ProfileToken có profile và session revision | Khách đăng nhập có lịch sử xuyên phiên, mỗi phiên vẫn có ý định riêng; token dài hơn một số version |
| B09 | REST/JSON và hai hợp đồng công khai/nội bộ riêng | Dễ thử nghiệm Java/Python và frontend; đổi transport chỉ khi measurement cho thấy cần |
| B10 | Cookie session + CSRF + same-origin cho browser | Hợp web local/triển khai reverse proxy; mobile/cross-origin cần thiết kế auth bổ sung |
| B11 | Java lọc catalog cuối cùng | Giá, availability và quyền hiển thị luôn theo store; model có thể trả dư để bù lọc |
| B12 | Stub chỉ hỗ trợ phát triển, thực nghiệm dùng artifact thật | Hai luồng tiến triển độc lập nhưng không nhầm mock với Hybrid đã hoàn thành |
| B13 | Không bật Redis/Kafka ngay | Giữ ít thành phần trong lát cắt đầu; bổ sung theo bottleneck và thay đổi semantics có kiểm soát |
| B14 | Article ID khác SKU ID; dataset khác operational identity | Giữ mapping ML nhất quán và không giả size/stock/user mapping từ H&M |
| B15 | Bản thiết kế nằm trong `backend/backend-design/`, code ở `backend/src/` | Hai backend developer làm việc trong cùng workspace; bỏ cây source Java giữ chỗ ngoài module Maven |

## Tham số đề xuất cần kiểm chứng

Các giá trị này giúp thiết kế có thể triển khai/kiểm thử cụ thể. Khi đổi phải cập nhật cùng contract/config và các tài liệu có liên quan.

| Tham số | Giá trị v0.1 | Tài liệu gốc |
| --- | --- | --- |
| JSON / schema | snake_case; revision decimal string; OpenAPI 3.1.1 khi triển khai | 04, 07 |
| Session idle / absolute | 30 phút / 24 giờ; impression nền không gia hạn | 04 |
| Event future skew / late window | 5 phút / 24 giờ | 04, 06 |
| Recommendation limit | Mặc định 12, min 1, max 50 | 04 |
| Candidate limit | min(5 × limit, 250) | 05 |
| Session history | Tối đa 100 event, 24 giờ | 05 |
| Purchase và summary | Tối đa 100 mục mỗi collection, cửa sổ 365 ngày | 05 |
| Inference payload | Tối đa 256 KiB, truncation có báo | 05 |
| Model timeouts | Connect 100 ms trong total 700 ms; compute <= 600 ms | 05 |
| Java recommendation deadline | 1.000 ms | 05, 07 |
| Mutation idempotency TTL | 24 giờ; không áp TTL này để xóa event_id dedup | 04 |
| Cart quote TTL | 10 phút, server kiểm tra giá lại khi tạo order | 04 |
| Cart quantity / currency | 1..99, một currency/cart | 03, 04 |
| Impression | >= 50% card trong viewport liên tục 1 giây; một lần/delivery-position | 04 |
| SLO/tải local thử nghiệm | Theo bảng riêng; chưa đo | 07 |

Nguồn sự thật cấu hình khi triển khai phải là một bộ config versioned. Bảng này là index; CI/contract test cần bắt sai khác giữa config, OpenAPI, Java và Python.

## Những điểm cần chốt trước phần implementation tương ứng

| Điểm | Giả định hiện tại / việc cần xác định |
| --- | --- |
| Frontend | Chưa chọn framework; chỉ cần thực hiện được cookie/CSRF, request ordering và event attribution |
| Java/Spring/Python versions | Chọn bản được hỗ trợ và tương thích dependency khi scaffold; không suy version từ ngày soạn |
| Login provider | Thiết kế chấp nhận local credential hoặc provider; cần chọn trước code auth, password reset và đăng ký chưa có contract chi tiết |
| Catalog demo | Chọn tập article có ảnh/metadata và nguồn được dùng; nếu cần cart, bổ sung SKU/giá synthetic có nhãn |
| LIVE stock/payment | Chưa trong v0.1; cần reservation, payment callbacks, refund và kiểm chứng trước bật LIVE checkout |
| Policy profile/Hybrid | Counts/time window đã phác thảo; trọng số, ngưỡng 4 trạng thái, CF/Sequential algorithm do ML chọn và version |
| Retention/privacy | Chốt thời gian giữ event/delivery/idempotency, xóa/ẩn danh và quyền export trước live; chưa tự bật xóa dữ liệu |
| Production SLO/topology | Đăng ký theo máy/tải thật; các budget hiện tại chỉ là mục tiêu demo |
| Snapshot export | Định dạng Parquet/JSONL và lịch xuất chốt cùng ML; export có cutoff, source, schema version và hash |

## Những điều thiết kế không dùng làm bằng chứng

- API real-time không tự chứng minh tăng CTR/conversion hoặc dự đoán mua chính xác.
- Trạng thái 3/4 không được suy ra chỉ từ số event khi CF/Sequential chưa hoạt động.
- H&M purchase-only không phải dữ liệu click/session; sample/demo không thay bằng chứng live.
- Top-12/7 ngày thuộc benchmark H&M v1, không phải giới hạn mọi endpoint web.
- Diagram, JSON mẫu, budget và acceptance matrix chưa được chạy như hệ thống thật.

## Nguồn tham khảo

- [README tổng quan — Recommendation Component](../../README.md#recommendation-component): ranh giới tích hợp và trạng thái bàn giao recommendation.
- [Roadmap hiện hành](../../README.md#development-roadmap): triển khai từng bước từ hợp đồng đến tích hợp và hoàn thiện.
- [Cấu trúc backend hiện tại](../README.md): package, lệnh chạy và quy ước phối hợp nhóm.
- [Spring Modulith](https://spring.io/projects/spring-modulith/): công cụ hỗ trợ mô tả/kiểm tra module trong ứng dụng Spring; có thể áp dụng khi cần, không bắt buộc thêm dependency ngay.
- [Spring Boot — Calling REST Services](https://docs.spring.io/spring-boot/reference/io/rest-client.html): RestClient cho ứng dụng đồng bộ thông thường, WebClient khi dùng reactive.
- [PostgreSQL — Transaction Isolation](https://www.postgresql.org/docs/16/transaction-iso.html): semantics snapshot của Repeatable Read; khi chọn PostgreSQL version cần đối chiếu tài liệu đúng bản và xử lý transaction retry.
- [OpenAPI 3.1.1](https://spec.openapis.org/oas/v3.1.1.html): định dạng hợp đồng API dự kiến sử dụng.
- [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html): định dạng Problem Details cho lỗi HTTP, kèm extension code/request_id của dự án.
- [FastAPI — Lifespan Events](https://fastapi.tiangolo.com/advanced/events/): nạp tài nguyên model trong vòng đời service.

Các lựa chọn boundary, token, timeout, TTL, ownership và fallback trong bộ tài liệu là thiết kế cho dự án này, không phải quy định bắt buộc từ các nguồn tham khảo.

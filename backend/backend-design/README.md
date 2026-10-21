# Bản thiết kế backend Java

## Mục đích

Thư mục này nằm trong `backend/` và lưu phương án thiết kế backend. Cấu trúc source đang áp dụng và lệnh chạy được mô tả trong [README backend](../README.md). Các module và vai trò bên dưới là ranh giới thiết kế; chỉ tạo package/lớp khi triển khai cần đến chúng.

Phương án cơ sở: Spring Boot dạng modular monolith, PostgreSQL, REST/JSON đến model service. Redis và queue là phần mở rộng khi có phép đo chứng minh nhu cầu; chọn các phiên bản tương thích khi bắt đầu implementation.

## Đọc theo thứ tự

| Tài liệu | Nội dung và người sử dụng |
| --- | --- |
| [01 — Kiến trúc và ranh giới](01-architecture.md) | Backend, frontend và ML thống nhất quyền sở hữu, dependency và luồng dữ liệu |
| [02 — Thiết kế OOP](02-domain-and-oop.md) | Entity, value object, aggregate, use case, port/adapter và quy tắc SOLID |
| [03 — Thiết kế database](03-database.md) | Mô hình quan hệ, khóa, bất biến, transaction và mapping catalog |
| [04 — Hợp đồng frontend](04-frontend-api.md) | Endpoint, DTO, ví dụ JSON, lỗi, session, phân trang và hành vi UI |
| [05 — Hợp đồng model service](05-model-service-contract.md) | Inference request/response, profile, version, catalog, timeout và fallback |
| [06 — Luồng real-time](06-realtime-and-consistency.md) | Sequence, deduplication, concurrency, login/logout và read-after-event |
| [07 — Quy tắc và nghiệm thu](07-engineering-and-acceptance.md) | Security, observability, contract test, tiêu chí kiểm chứng và các bước triển khai |
| [08 — Quyết định và điểm còn mở](08-decisions.md) | Lý do lựa chọn, giả định, tham số thử nghiệm và nguồn tham khảo |

## Phạm vi

Phác thảo đủ các module identity/session, catalog, cart, wishlist, order, behavior/profile và recommendation. Lát cắt triển khai đầu tiên chỉ cần session, đọc catalog, ghi view/click/impression, hồ sơ và đề xuất Popularity + Content. Cart/wishlist/order có thiết kế biên để bổ sung sau.

Thanh toán thật, vận chuyển, khuyến mãi, CMS, quản trị đầy đủ và xử lý dữ liệu quy mô lớn nằm ngoài lát cắt đầu tiên. Đơn hàng demo được ghi nguồn demo; không tạo bằng chứng mua hàng thật.

## Quy ước bắt buộc xuyên suốt

1. Frontend gọi Java; frontend không truy cập database hoặc gọi model service trực tiếp.
2. Java xác định chủ thể từ session đã xác thực, không tin `user_id` do frontend khai báo.
3. PostgreSQL là nguồn dữ liệu bền. Python không trực tiếp đọc/ghi các bảng nghiệp vụ.
4. `article_id` là chuỗi, giữ số 0 đầu. Model đề xuất article; cart/order chọn SKU cụ thể nếu có biến thể.
5. Event, snapshot hồ sơ và response đề xuất liên kết bằng ID và version. Không nhận event thành công trước khi transaction commit.
6. Model trả ID và thứ tự; Java sở hữu giá, tồn kho, quyền hiển thị và DTO sản phẩm cuối cùng.
7. Có fallback rõ nguồn; nguồn CF/Sequential chưa hoạt động không được báo là đã tham gia.
8. Training chạy ngoài request path; triển khai model mới qua artifact bất biến có phiên bản.
9. JSON dùng `snake_case`, thời gian UTC RFC 3339, revision là chuỗi số để frontend không mất độ chính xác.
10. DTO giao tiếp, domain object và persistence entity là ba vai trò riêng; không trả JPA entity ra frontend.

Các JSON trong tài liệu là ví dụ minh họa hợp đồng, không phải fixture đã chạy. Các ID UUID minh họa không đại diện dữ liệu người dùng thật. Tên method là phác thảo, chưa phải source Java.

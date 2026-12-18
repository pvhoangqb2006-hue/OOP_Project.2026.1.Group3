# Kiểm thử tích hợp real-time — 18/12/2026

## Kiến trúc đã triển khai

- PostgreSQL V007 lưu từng recommendation request và từng hồ sơ hành vi trong bảng riêng. Đơn đã giao và thanh toán được đồng bộ vào projection có index trong cùng giao dịch thay đổi đơn. Tương tác và hồ sơ hành vi cập nhật trong cùng giao dịch nhẹ, có khóa theo chủ sở hữu để đảm bảo không mất bộ đếm khi ghi đồng thời.
- Java dùng revision PostgreSQL để kiểm tra cache dữ liệu đọc. Các lượt recommendation, đọc catalog phân trang và giao dịch tracking đã tách khỏi quá trình đọc/ghi toàn bộ snapshot của cửa hàng. Việc kiểm tra tồn kho cuối cùng dùng snapshot mới nhất và giữ khóa đọc ngắn cho đến khi lưu request.
- Java và Python dùng khóa catalog để tái sử dụng phạm vi sản phẩm và metadata. Model dùng lại mask eligibility. Khi khóa chưa tồn tại, Java tự đăng ký lại catalog với thời gian chờ đồng bộ riêng 2 giây. Timeout của các lượt thông thường vẫn là 800 ms.
- Cosine TF-IDF truy hồi từ mảng điểm NumPy và chấm lại tập 200 ứng viên như chính sách đã chọn. Đối chứng Kaggle cho cả 4 hồ sơ vẫn khớp thứ tự 200/200 ứng viên và 12/12 kết quả.

## Phương pháp

So sánh với benchmark trước trên i5-1235U, RAM khoảng 8 GB, PostgreSQL 18 chạy trong Docker cùng Python một tiến trình, Java 25. Catalog tổng hợp dùng 105.542 ID thật của model, một variant mỗi sản phẩm, một sản phẩm hết hàng. Ba tài khoản và năm đơn đã giao, thanh toán ở các ngày khác nhau được tạo qua domain ứng dụng. DB sử dụng role runtime giới hạn đúng quyền trong hướng dẫn, schema được tạo và áp dụng V007 hai lần để kiểm tra migration chạy lại an toàn. Artifact refit có cùng SHA-256 nội dung và cùng model version `1.2.0+2bb50226691f`.

Lần cuối chạy từ JAR frontend của Maven reactor, bao gồm backend hoàn chỉnh và service Python từ Docker image triển khai. Đo 288 lượt trực tiếp Python, 120 lượt API Java ở catalog đầy đủ, thêm 5 lượt trang shop và 5 lượt trang chi tiết sản phẩm đã làm nóng. Các lượt dùng model đều trả 12 sản phẩm hợp lệ, đồng thời giữ đúng route, thuật toán và mapping. Khối thử tải hỗn hợp gồm cold, repeat, hybrid recent và hybrid stale. Các mẫu tuần tự Java có 8 lượt mỗi nhóm history và 6 lượt ở RELATED/CART.

## Kết quả API trên catalog đầy đủ, tính bằng ms

| Đo | P95 trước cải tiến | P95 sau cải tiến |
|---|---:|---:|
| Python tuần tự, gộp 4 nhóm | 173,42 | 31,32 |
| Python hỗn hợp 4 đồng thời | 596,29 | 41,49 |
| Python hỗn hợp 8 đồng thời | 1.157,05 | 62,52 |
| Java + PostgreSQL + Python tuần tự, 44 mẫu | 6.794,89 | 77,49 |
| Java + PostgreSQL + Python 2 đồng thời, 12 mẫu | 11.950,38 | 82,42 |
| Java + PostgreSQL + Python 4 đồng thời, 32 mẫu | Chưa đo trước tối ưu | 78,54 |
| Java + PostgreSQL + Python 8 đồng thời, 32 mẫu | Chưa đo trước tối ưu | 131,27 |

P95 theo từng nhóm API Java.

| Nhóm/endpoint | P95 (ms) |
|---|---:|
| Cold | 57,27 |
| Repeat | 66,54 |
| Hybrid recent | 97,73 |
| Hybrid stale | 68,83 |
| Related | 74,65 |
| Cart | 81,16 |

Throughput đầu cuối đạt 74,24 request/giây ở 4 đồng thời và 93,43 request/giây ở 8 đồng thời trong đợt thử hỗn hợp ngắn. Payload Java-to-Python sau đồng bộ còn khoảng 20,7–21,2 KB, giảm từ 1,39 MB. Payload snapshot PostgreSQL vẫn tồn tại khoảng 28,82 MB cho các chức năng ghi khác, nhưng revision không đổi trong các lượt recommendation, render HTML và tracking đã đo. Bộ nhớ container Python sau thử tải khoảng 273,4 MiB.

| Render HTML trên catalog đầy đủ | P50 (ms) | P95 (ms, n=5) |
|---|---:|---:|
| `/shop` | 493,77 | 545,20 |
| `/product` | 553,55 | 623,53 |

Các trang đã trả HTML chứa liên kết sản phẩm kèm recommendation ID. Lượt benchmark có phiên đăng nhập đã thiết lập. Kết quả nghiệm thu API dựa trên mục tiêu đã đặt là P95 ≤500 ms, ít nhất 99% trả đúng phiên bản model và tất cả kết quả còn hàng; lần đo tải ổn định đạt mục tiêu này.

## Kiểm tra chức năng

| Hạng mục | Kết quả |
|---|---|
| Cold, Repeat, Hybrid recent/stale, Related, Cart | Đạt |
| 117 test Java backend, 6 test Java frontend, 12 test Python | Đạt |
| Spring Boot Maven reactor `package` | Đạt |
| Docker Compose từ gói triển khai, không mount artifact bên ngoài | Health UP, top 12 khớp Kaggle |
| SHA-256 cả 4 thành phần NPZ, manifest, mapping | Đạt |
| V007 chạy lại và role DB runtime giới hạn quyền | Đạt |
| Tracking theo request_id, kiểm tra owner/product, event trùng | Đạt |
| 8 ghi đồng thời cùng event ID, 8 click riêng | 9 accepted, 7 duplicate, bộ đếm hành vi tăng đúng 9 |
| Hoàn tiền | Projection giảm từ 5 xuống 4 đơn đã giao; route chuyển sang `repeat_pop` |
| Thay đổi tồn kho từ tiến trình Java khác | Loại chính xác sản phẩm vừa hết hàng |
| Backfill bản ghi cũ và hồ sơ hành vi từ snapshot | Đạt |
| Restart Python, Java đồng bộ lại catalog | Đạt |
| Python ngừng hoạt động | Trả 12 gợi ý hợp lệ bằng `rules-1.0`, lý do `UNAVAILABLE` |

## Các đường dẫn chậm và điều kiện hệ thống thực tế

Lần đầu đăng ký catalog đầy đủ mất khoảng 1,46 giây đầu cuối, vẫn nhận đúng phiên bản mô hình. Khi tiến trình Java khác thay đổi tồn kho, request đầu tiên ghi nhận revision mới mất khoảng 3,44 giây vì phải làm mới snapshot lớn và đồng bộ phạm vi đủ điều kiện. Các lượt warm đã được đo sau khi cache sẵn sàng. Đường ghi checkout, đăng ký phiên lần đầu và các chức năng nghiệp vụ thay đổi snapshot vẫn sử dụng cơ chế persistence hiện có. Catalog mốc một variant/sản phẩm giúp so sánh cùng cấu hình trước cải tiến; dữ liệu thực trên server có nhiều variant và lưu lượng website khác với dữ liệu thử nghiệm. Cần chạy benchmark trên máy server thật nếu cần cam kết SLA hoặc triển khai nhiều instance Java đồng thời.

Migration, gói thực thi cùng artifact và lệnh khởi động được mô tả trong [README](README.md). Không có dữ liệu H&M CSV, tài khoản thử hoặc mật khẩu thực trong gói triển khai.

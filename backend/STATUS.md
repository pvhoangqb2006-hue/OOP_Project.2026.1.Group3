# Tiến độ backend sau tích hợp

Đối chiếu 20 mục trong **Thống kê Backend.docx** ngày 14/11/2026. Có **15 mục dùng được ở phạm vi demo, 4 mục triển khai một phần và 1 mục chưa tích hợp**. Các tỷ lệ cũ trong bảng được giữ để tham chiếu. Cột hiện tại mô tả phạm vi đã kiểm chứng theo từng mục.

Module `backend/` có 65 thao tác HTTP. Lệnh `mvnw.cmd clean verify` trên Java 25 chạy **111 test trong 57 lớp kiểm thử**, tăng từ 64 test trong bảng gốc, và tạo executable JAR.

| Mục | Mốc cũ | Hiện tại | Phần còn lại |
| --- | ---: | --- | --- |
| Khởi tạo, cấu trúc OOP | 100% | **Đủ cho demo.** Các API và thành phần mới giữ cách phân tầng và tiêm phụ thuộc của module. | Tiếp tục dùng các port khi bổ sung adapter thực tế. |
| Đăng ký, đăng nhập, hồ sơ | 85% | **Đủ cho demo.** API đổi mật khẩu kiểm tra mật khẩu cũ và đổi ID phiên. Có thể cấu hình origin frontend để dùng cookie và CSRF. | Lưu tài khoản và phiên bền vững. |
| Tra cứu sản phẩm | 75% | **Đủ cho demo.** API tìm kiếm, lọc, sắp xếp, danh mục, chi tiết, sản phẩm tương tự và liên quan. | |
| Giỏ hàng, báo giá | 85% | **Đủ cho demo.** Giỏ khách ẩn danh, gộp giỏ lúc đăng nhập, kiểm tra revision và phát hành báo giá mới khi tải lại. | Lưu giỏ và báo giá bền vững. |
| Đặt hàng, quản lý đơn | 80% | **Đủ cho demo.** Phân trang và API thanh toán lại. Checkout chặn lần tạo đơn khác khi khách còn thanh toán đang chờ kết quả. Gửi lại cùng khóa sau đối soát trả kết quả checkout đã lưu. | Lưu đơn, giữ hàng và biên nhận chống trùng qua lần khởi động lại. |
| Voucher | 70% | **Đủ cho demo.** API quản lý voucher cố định và phần trăm, hạn dùng, số lượt và trạng thái. | Lưu voucher và số lượt trên database. |
| Quản trị sản phẩm, danh mục, giá | 60% | **Đủ cho demo.** API quản trị sản phẩm, ảnh, danh mục, giá và duyệt thay đổi. Kiểm tra lại danh mục đích lúc duyệt. | Lưu sản phẩm, danh mục và yêu cầu duyệt trên database. |
| Kho, nhập hàng | 60% | **Đủ cho demo.** API xem kho và lập yêu cầu điều chỉnh hoặc nhập hàng. Kiểm tra revision khi duyệt. | Giao dịch và khóa trên PostgreSQL. |
| Quản lý khách hàng, nhân viên | 60% | **Đủ cho demo.** API tìm/lọc, khóa/mở/xóa khách và quản lý nhân viên theo quyền. | Lưu dữ liệu trên database. |
| Thanh toán, giao hàng demo | 60% | **Đủ cho demo.** API tạo vận đơn, xác nhận giao và đối soát tự động/thủ công với gateway giả lập. | Gateway thật và đối soát qua lần khởi động lại nếu chuyển sang triển khai thực tế. |
| Hoàn tiền | 60% | **Đủ cho demo.** API gửi, xem, duyệt, từ chối và đối soát hoàn tiền chưa rõ kết quả. | Lưu đơn, yêu cầu hoàn tiền và trạng thái đối soát bền vững. |
| Báo cáo | 60% | **Đủ cho demo.** API báo cáo bán hàng theo khoảng ngày và theo quyền. | Truy vấn và kiểm thử với dữ liệu PostgreSQL. |
| Recommendation | 15% | **Một phần.** API, provider HTTP, Python stub, timeout, giới hạn phản hồi và fallback đã hoạt động. | Tích hợp và đánh giá mô hình gợi ý thật. |
| Phiên ẩn danh, hồ sơ hành vi | 20% | **Đủ cho demo.** Có hồ sơ ẩn danh với token băm tại server, có thể khôi phục và gộp dữ liệu lúc đăng nhập. | Lưu hồ sơ và phiên bền vững. |
| Event tracking | 0% | **Đủ cho demo.** API gửi lẻ/gửi lô, chống trùng, cập nhật hành vi, ghi sự kiện mua và kiểm tra chủ lượt gợi ý. | Lưu sự kiện bền vững, giới hạn lượt gửi khi triển khai. |
| Wishlist/yêu thích | 0% | **Đủ cho demo.** Domain, service, API và test cho khách ẩn danh cũng như tài khoản. | Lưu wishlist bền vững. |
| PostgreSQL và persistence | 0% | **Đủ cho demo.** Profile `postgres` lưu trạng thái backend qua V004 và có thể nhập một phần catalog H&M. | Chuẩn hóa dữ liệu nghiệp vụ thành các bảng quan hệ và lưu phiên HTTP bền vững. |
| Hợp đồng API, tài liệu | 40% | **Một phần.** Có OpenAPI và kiểm tra đường dẫn, phương thức, tham chiếu nội bộ. | Kiểm tra schema và ví dụ với response thực tế. |
| Kiểm thử | 65% | **Một phần.** Có test nghiệp vụ, console, HTTP, quyền, chống trùng, rollback và hồi quy. Đã chạy thử executable JAR với Python stub. | Test PostgreSQL, E2E với frontend, mô hình thật và kiểm thử tải. |
| Vận hành, triển khai | 15% | **Một phần.** Có Maven Wrapper, executable JAR, request ID và cấu hình origin. | Docker, CI/CD, health/metrics của backend, rate limiting, cache và đo hiệu năng. |

# Backend

Ứng dụng Java của hai thành viên backend, gồm lead và một backend developer. Tài liệu thiết kế nằm trong [backend-design/](backend-design/README.md).

## Cấu trúc hiện tại

```text
backend/
├── backend-design/           # Tài liệu thiết kế, hợp đồng và nghiệm thu
├── src/main/java/group3/     # MainApplication và HelloController
├── src/main/resources/      # Cấu hình Spring
├── src/main/frontend/       # Bootstrap Vaadin hiện có
├── src/test/java/group3/    # Test Java
├── .mvn/                    # Cấu hình Maven wrapper
├── pom.xml
├── mvnw
└── mvnw.cmd
```

Cấu hình hiện có: Java 25, Spring Boot 4.1.1 và Vaadin 25.2.8. Ứng dụng mới có `GET /` trả `Hello World!`; chức năng nghiệp vụ và các hợp đồng trong tài liệu chưa được triển khai.

## Chạy và kiểm tra

Từ thư mục `backend/` trên Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

```powershell
.\mvnw.cmd clean test
```

Trên Linux/macOS dùng `./mvnw`. Cài Java 25 và cấu hình `JAVA_HOME` trước khi chạy. Maven wrapper tải Maven và dependencies khi cần. Thư mục `target/` và tài nguyên Vaadin trong `src/main/frontend/generated/` được sinh tự động và không đưa vào Git.

## Quy ước làm việc

- Dùng một package gốc `group3` cho source và test để Spring tự quét các class bên dưới.
- Khi có class thực tế, bổ sung package `controller`, `service`, `model`, `repository`, `dto` hoặc `config` theo nhu cầu. Không dựng sẵn thư mục rỗng hay thêm nhiều tầng cho một chức năng nhỏ.
- Controller xử lý HTTP; service điều phối nghiệp vụ; model giữ trạng thái và quy tắc; repository đảm nhiệm persistence; DTO là dữ liệu giao tiếp. Chỉ thêm interface khi cần một ranh giới hoặc nhiều cách triển khai.
- Chia việc theo chức năng: người nhận một chức năng làm các class và test liên quan. Lead review các thay đổi ảnh hưởng API, cấu hình hoặc nhiều chức năng.
- SQL và seed phối hợp với người phụ trách [database/](../database/README.md). API và DTO phối hợp với người phụ trách [frontend/](../frontend/README.md).
- Tài liệu backend là phương án thiết kế; tạo thêm module hoặc lớp khi triển khai thực tế cần đến chúng.

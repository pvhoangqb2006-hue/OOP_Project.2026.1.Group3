# Chạy Recommendation Service cạnh PostgreSQL

Xem [kết quả benchmark tích hợp](BENCHMARK.md) trước khi triển khai trên máy chủ thực tế.

Để triển khai hai máy, nâng database hiện hữu và chạy thử toàn bộ website, xem [hướng dẫn chi tiết](DEPLOYMENT_GUIDE.md). Dùng `benchmark_live.py` để đo HTTP qua backend thật sau khi triển khai.

Gói triển khai chứa mã phục vụ và artifact đã refit đến hết 22/09/2020, release `hm-cohort-tuned-20261218-135017-045d16`. Không cần notebook, dữ liệu CSV hoặc GPU để phục vụ gợi ý. ZIP model lưu dữ liệu tổng hợp theo article, từ vựng và ma trận đã fit, không chứa hồ sơ khách H&M. Model có thể nạp bằng CPU và dùng trong cùng máy chủ database đang có.

## 1. Nâng schema database hiện có

Áp dụng V007 bằng role sở hữu các bảng, sau V004–V006. Lệnh chạy ở thư mục gốc repo.

```bash
psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/migrations/V007__realtime_recommendations.sql
```

Nếu backend dùng role riêng (ví dụ `fashion_backend`), cấp các quyền sau bằng role quản trị database.

```sql
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_recommendation_records TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_recommendation_purchases TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_behavior_profiles TO fashion_backend;
```

Các quyền V004–V006 vẫn cần theo tài liệu backend. Migration V007 có thể chạy lại. Restart tất cả instance Java bằng mã mới để backfill đơn đã giao và thanh toán, hồ sơ hành vi và các bản ghi gợi ý trước đó. Tín hiệu mua được cập nhật cùng giao dịch thay đổi đơn, sự kiện và hồ sơ hành vi được ghi cùng giao dịch riêng. Catalog đọc từ cache xác thực revision trong database, dữ liệu H&M import hiện có vẫn dùng được. Thay đổi tồn kho và catalog phải đi qua nghiệp vụ backend hiện hành để state cửa hàng được cập nhật nhất quán.

## 2. Khởi động Python

```bash
docker compose -f deployment/recommendation/compose.yaml up -d --build --wait
curl http://127.0.0.1:8001/health
```

Health cần báo `UP`, `article_count` 105542, algorithm `cohort_tuned_full_pool_v1` và release `hm-cohort-tuned-20261218-135017-045d16`. Compose chỉ tạo dịch vụ recommendation. ZIP được đóng vào image và xác minh checksum khi khởi động.

Mặc định bind cổng 8001 trên loopback. Nếu Java chạy ở máy khác, đặt `RECOMMENDATION_BIND_IP` thành địa chỉ mạng riêng của server trước khi chạy Compose và cho phép máy Java truy cập cổng đó. Endpoint chỉ dành cho backend trên mạng tin cậy.

## 3. Chạy Java

Sử dụng DB_URL, DB_USER và DB_PASSWORD của cấu hình database hiện tại. Ví dụ Linux khi Java cùng host với Python.

```bash
export FASHION_RECOMMENDATION_PROVIDER=http
export FASHION_RECOMMENDATION_URL=http://127.0.0.1:8001/v1/recommendations
export FASHION_CATALOG_IMPORT_LIMIT=105542
bash backend/mvnw -f backend/pom.xml package
java -Duser.timezone=UTC -jar backend/target/fashion-store-backend-exec.jar --spring.profiles.active=postgres
```

Nếu Java cùng website được chạy bằng `python main.py`, đặt các biến môi trường tương tự trước khi chạy. Khi catalog đã được import toàn bộ vào backend có thể bỏ import-limit để tránh import lại khi restart. Với backend trên máy khác, thay URL thành địa chỉ riêng của server Python.

```bash
curl 'http://127.0.0.1:8080/api/v1/recommendations/home?limit=12'
```

Kiểm tra `model_version` bằng `1.2.0+2bb50226691f`, `items` có sản phẩm đang bán và dữ liệu fallback. Khi dịch vụ Python không khả dụng Java tự dùng luật dự phòng. Model nhận snapshot catalog bằng khóa cache, gửi lại full catalog nếu service khởi động lại hoặc cache bị loại bỏ. Backend luôn kiểm tra trạng thái bán và tồn kho theo revision PostgreSQL trước khi ghi request.

## 4. Theo dõi và cập nhật

```bash
docker compose -f deployment/recommendation/compose.yaml logs -f recommendation
```

Sau khi cập nhật model, thay ZIP release đã xác minh, build lại image và restart container. Tải lại toàn bộ catalog tự động ở lượt gọi kế tiếp. Mỗi lượt gợi ý lưu bản ghi độc lập trong `backend_recommendation_records`; có thể dùng request_id để đối chiếu click/impression qua `backend_interaction_events`.

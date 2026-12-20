# Chạy Recommendation Service cạnh PostgreSQL

## Cập nhật nhanh trên máy đã có schema V008

Chạy tại thư mục gốc repo. Dùng Docker Compose v2 trở lên, giữ nguyên database và cấu hình Tailscale. Nếu Java đang dùng HTTP tới container trên cùng máy, có thể giữ web đang chạy và chỉ cập nhật dịch vụ Python.

```sh
git pull --ff-only
python3 main.py --recommendation-only
curl -fsS http://127.0.0.1:8001/health
```

Lệnh trên so sánh `build_id` tại `/health` với nội dung hai ZIP, Dockerfile, Compose và danh sách thư viện. Nếu bản đang chạy khớp và khỏe, launcher bỏ qua bước build. Lần đầu chuyển từ container cũ sẽ cập nhật một lần. Khi thay container, một vài request có thể dùng luật dự phòng trong lúc Python khởi động. Java tự gửi lại catalog khi cache mới còn trống. Phiên bản kỳ vọng là `1.3.0+2bb50226691f`.

Khi cần khởi động cả web, dừng tiến trình web cũ trên cùng cổng rồi chạy `python3 main.py --no-browser`. Lệnh này đã bao gồm kiểm tra recommendation. Giữ `--lan` nếu đang phục vụ trực tiếp qua địa chỉ LAN. Nếu Tailscale Serve đang chuyển tiếp đến localhost, giữ bind mặc định.

- Biến môi trường đã export được ưu tiên. Để lưu cấu hình một lần, sao chép [mẫu](../../.env.example) thành `.env` ở gốc repo nếu chưa có file và điền JDBC URL, role và mật khẩu hiện có. Trên Linux dùng `chmod 600 .env`. Không commit file này.
- Mặc định launcher dùng HTTP trên `127.0.0.1:8001`. Nếu đã đổi IP hoặc cổng container, giữ nguyên `RECOMMENDATION_BIND_IP` và `RECOMMENDATION_PORT` trên máy chạy Docker. Tránh mở cổng model ra Internet.
- Khi chạy Java trên máy khác, đặt `FASHION_RECOMMENDATION_URL=http://<IP-riêng>:8001/v1/recommendations` và `RECOMMENDATION_MANAGED=false` trên máy Java. Chạy lệnh cập nhật container trên máy Python. Dùng `FASHION_RECOMMENDATION_PROVIDER=rules` nếu chủ động chọn chế độ không cần model.
- Launcher không chạy migration hay tạo lại PostgreSQL. Với server đã có dữ liệu, giữ nguyên cấu hình import catalog trước đây.

## Kiểm tra thay đổi thuật toán

`PERSONALIZED` gom màu theo mã sản phẩm H&M, ưu tiên tương tác gần đây và tìm các mẫu gần từng sản phẩm đã tương tác. Tám vị trí đầu luân phiên theo loại sản phẩm còn hàng. Khi có đủ ứng viên thuộc ba loại, mỗi loại xuất hiện tối đa ba lần. `RELATED` ưu tiên bốn mẫu cùng loại với trang chi tiết đang mở. Hai danh sách loại mẫu vừa tương tác và các màu khác của mẫu đó. `HOME` và `CART` giữ nguyên cách tính.

Mã chạy trong container nằm ở [service/fashion_model](service/fashion_model). Khi sửa mã, chạy các lệnh dưới đây với Python đã cài [thư viện phục vụ](requirements-serve.txt). Commit cả mã và ZIP vừa đóng gói. Máy triển khai dùng trực tiếp ZIP trong Git.

```sh
python3 deployment/recommendation/package_service.py
python3 deployment/recommendation/test_service.py -v
python3 deployment/recommendation/test_launcher.py -v
```

Test dùng đúng artifact H&M và ba mã `0153115043`, `0403844001`, `0176209023`. Test cũng đảo thứ tự, thêm biến thể `0153115019`, kiểm tra catalog nhỏ và đối chiếu từng file trong ZIP với mã nguồn.

## Cài đặt lần đầu hoặc triển khai thủ công

Xem [kết quả benchmark tích hợp](BENCHMARK.md) trước khi triển khai trên máy chủ thực tế.

Để triển khai hai máy, nâng database hiện hữu và chạy thử toàn bộ website, xem [hướng dẫn chi tiết](DEPLOYMENT_GUIDE.md). Dùng `benchmark_live.py` để đo HTTP qua backend thật sau khi triển khai.

Gói triển khai chứa mã phục vụ và artifact đã refit đến hết 22/09/2020, release `hm-cohort-tuned-20261218-135017-045d16`. Không cần notebook, dữ liệu CSV hoặc GPU để phục vụ gợi ý. ZIP model lưu dữ liệu tổng hợp theo article, từ vựng và ma trận đã fit, không chứa hồ sơ khách H&M. Model có thể nạp bằng CPU và dùng trong cùng máy chủ database đang có.

## 1. Nâng schema database hiện có

Áp dụng V007 và V008 bằng role sở hữu các bảng, sau V004–V006. Lệnh chạy ở thư mục gốc repo.

```bash
psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/migrations/V007__realtime_recommendations.sql
psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/migrations/V008__confirmed_purchase_recommendations.sql
```

Nếu backend dùng role riêng (ví dụ `fashion_backend`), cấp các quyền sau bằng role quản trị database.

```sql
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_recommendation_records TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_recommendation_purchases TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_behavior_profiles TO fashion_backend;
```

Các quyền V004–V006 vẫn cần theo tài liệu backend. Migration V007 và V008 có thể chạy lại. Restart tất cả instance Java bằng mã mới để backfill đơn đã xác nhận, hồ sơ hành vi và các bản ghi gợi ý trước đó. Lịch sử mua cá nhân được cập nhật khi đơn xác nhận thành công, và loại bỏ khi đơn hủy hoặc hoàn tiền. Mức bán chạy toàn cửa hàng và sản phẩm thường mua cùng vẫn dựa trên đơn đã giao và thanh toán. Tín hiệu mua được cập nhật cùng giao dịch thay đổi đơn, sự kiện và hồ sơ hành vi được ghi cùng giao dịch riêng. Catalog đọc từ cache xác thực revision trong database, dữ liệu H&M import hiện có vẫn dùng được. Thay đổi tồn kho và catalog phải đi qua nghiệp vụ backend hiện hành để state cửa hàng được cập nhật nhất quán.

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

Kiểm tra `model_version` bằng `1.3.0+2bb50226691f`, `items` có sản phẩm đang bán và dữ liệu fallback. Khi dịch vụ Python không khả dụng Java tự dùng luật dự phòng. Model nhận snapshot catalog bằng khóa cache, gửi lại full catalog nếu service khởi động lại hoặc cache bị loại bỏ. Backend luôn kiểm tra trạng thái bán và tồn kho theo revision PostgreSQL trước khi ghi request.

### Gợi ý dành cho khách hàng

`Picked for you` gọi placement `PERSONALIZED`. Khi chưa có tín hiệu cá nhân, model dùng Popularity hoặc lịch sử mua theo chính sách cohort. Khi có click, view, favorite hoặc add to cart, model bổ sung hồ sơ tương tác vào truy hồi nội dung và cộng tác, kể cả khi khách chưa mua hàng. Tỷ trọng tăng theo các article đã tương tác (35%, 50%, 65%, tối đa 80%). Những khách đã mua hàng vẫn có thể nhận gợi ý mua lại và mua tiếp theo bên cạnh sở thích mới. `Hot Hits` tiếp tục dùng mức phổ biến toàn cửa hàng.

### Gợi ý trên trang chi tiết

`You may also like` gọi placement `RELATED` cùng các tương tác của phiên hoặc tài khoản. Khi khách tương tác với các article khác sản phẩm đang xem, model tăng dần tỷ trọng hồ sơ cá nhân (25%, 50%, 75%, tối đa 80%) trong truy hồi nội dung và cộng tác. Nạp lại trang hay click lặp cùng article không làm tăng số article đã tương tác. Model vẫn giữ ngữ cảnh của sản phẩm đang xem khi đủ tín hiệu cá nhân hóa.

## 4. Theo dõi và cập nhật

```bash
docker compose -f deployment/recommendation/compose.yaml logs -f recommendation
```

Sau khi cập nhật model, thay ZIP release đã xác minh, build lại image và restart container. Tải lại toàn bộ catalog tự động ở lượt gọi kế tiếp. Mỗi lượt gợi ý lưu bản ghi độc lập trong `backend_recommendation_records`; có thể dùng request_id để đối chiếu click/impression qua `backend_interaction_events`.

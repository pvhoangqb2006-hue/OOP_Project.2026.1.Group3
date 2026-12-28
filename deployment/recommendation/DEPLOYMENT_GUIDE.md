# Hướng dẫn triển khai hệ thống trên hai máy

Với máy đã áp dụng V008 và đang chạy web, xem [cập nhật nhanh](README.md#cập-nhật-nhanh-trên-máy-đã-có-schema-v008). Bản 1.3.0 dùng lại trọng số và dữ liệu hiện có.

Hướng dẫn này dành cho trường hợp một thành viên sở hữu PostgreSQL đã import H&M và chạy Python Recommendation Service, thành viên còn lại chạy website Java. Hai máy kết nối qua LAN hoặc Tailscale. Nếu website cũng chạy trên database server, sử dụng loopback cho kết nối nội bộ.

## 1. Chuẩn bị

| Thành phần | Máy chạy | Cổng ví dụ |
|---|---|---:|
| PostgreSQL hiện có | Database server | 5432 |
| Python Recommendation Service | Database server | 8001 |
| Website Java và REST API | Máy chạy website | 8080 |

Ví dụ IP riêng của database server là `192.168.1.50`, tên database là `fashion_store`, role JDBC là `fashion_backend`. Thay những giá trị này bằng thông tin thực tế của nhóm. Nếu PostgreSQL được ánh xạ sang cổng khác, dùng đúng cổng hiện có. Máy database cần PostgreSQL đang hoạt động, Docker Engine hoặc Docker Desktop với Compose v2. Máy website cần JDK 25, Python 3 và mạng để Maven tải thư viện lần đầu. Các lệnh build service tải dependency Python đã ghim phiên bản; model refit 17,51 MB được đóng gói cùng code.

Trên máy phát triển, kiểm tra thay đổi và đưa toàn bộ code đã cập nhật lên nhánh chung, gồm `backend`, `frontend`, `database/migrations/V007__realtime_recommendations.sql`, `database/migrations/V008__confirmed_purchase_recommendations.sql` và `deployment/recommendation/`. Giữ nguyên raw H&M CSV, notebook và mật khẩu trong phạm vi lưu trữ riêng.

Trên mỗi máy sau khi nhánh đã được cập nhật:

```sh
git status --short
git pull --ff-only origin main
```

Lệnh trên giả sử đang dùng nhánh `main`, working tree đã được chuẩn bị để pull. Kiểm tra thư mục `deployment/recommendation/` có `Dockerfile`, `compose.yaml`, `requirements-serve.txt`, `fashion-recommendation-service.zip`, `hm-cohort-tuned-release.zip`, `benchmark_live.py` và tài liệu này.

## 2. Máy chủ database — nâng schema PostgreSQL

Trong thời gian nâng cấp, dừng các instance Java phiên bản cũ đang ghi lên database chung. Từ máy chủ database, sao lưu database bằng role có quyền backup. Ví dụ Linux:

```bash
pg_dump -h 127.0.0.1 -p 5432 -U postgres -W -d fashion_store -Fc -f "$HOME/fashion_store_before_v007.dump"
```

PowerShell có thể dùng cùng lệnh và đặt đường dẫn sao lưu bằng `-f "$env:USERPROFILE\fashion_store_before_v007.dump"`. Tệp sao lưu lưu ngoài repository. Nếu database chạy trong container, dùng công cụ backup đang được nhóm sử dụng hoặc chạy `pg_dump` trong container và sao chép tệp backup ra host.

Kết nối PostgreSQL bằng role sở hữu schema (ví dụ `postgres`), chạy truy vấn kiểm tra migration hiện có:

```sql
SELECT current_database(), current_user;
SELECT to_regclass('public.products') AS source_catalog,
       to_regclass('public.backend_store_state') AS v004,
       to_regclass('public.backend_http_session') AS v006,
       to_regclass('public.backend_interaction_events') AS events,
       to_regclass('public.backend_recommendation_records') AS v007;

SELECT column_name
FROM information_schema.columns
WHERE table_schema = 'public' AND table_name = 'users'
  AND column_name = 'backend_user_id';
```

Nếu V004–V006 đã được cài đặt, áp dụng V007 và V008. Từ gốc repository trên database server:

```sh
psql -h 127.0.0.1 -p 5432 -U postgres -W -d fashion_store -X -v ON_ERROR_STOP=1 -f database/migrations/V007__realtime_recommendations.sql
psql -h 127.0.0.1 -p 5432 -U postgres -W -d fashion_store -X -v ON_ERROR_STOP=1 -f database/migrations/V008__confirmed_purchase_recommendations.sql
```

Nếu database thiếu migration V004, V005 hoặc V006, áp dụng các file còn thiếu theo thứ tự trong [Database README](../../database/README.md#backend-api-persistence) rồi chạy V007 và V008. V004 khởi tạo singleton state nên chỉ chạy khi chưa có bảng này. V007 và V008 được thiết kế chạy lại an toàn. V008 bổ sung lịch sử đơn xác nhận cho đề xuất cá nhân và cờ settled để giữ thống kê bán hàng đã hoàn tất.

Trường hợp PostgreSQL nằm trong một Docker container, tìm tên container hiện có với `docker ps` và áp dụng vào chính container đó. Hai lệnh sau chạy được ở cả PowerShell và Bash khi thay `TEN_CONTAINER_DB` bằng tên thực tế:

```sh
docker cp database/migrations/V007__realtime_recommendations.sql TEN_CONTAINER_DB:/tmp/V007__realtime_recommendations.sql
docker exec -it TEN_CONTAINER_DB psql -U postgres -d fashion_store -X -v ON_ERROR_STOP=1 -f /tmp/V007__realtime_recommendations.sql
docker cp database/migrations/V008__confirmed_purchase_recommendations.sql TEN_CONTAINER_DB:/tmp/V008__confirmed_purchase_recommendations.sql
docker exec -it TEN_CONTAINER_DB psql -U postgres -d fashion_store -X -v ON_ERROR_STOP=1 -f /tmp/V008__confirmed_purchase_recommendations.sql
```

Nếu sử dụng pgAdmin, mở Query Tool đúng database bằng role sở hữu schema, mở và thực thi lần lượt toàn bộ file V007 và V008.

### Cấp quyền cho role Java

Chạy các lệnh dưới đây trong database `fashion_store` bằng role quản trị. Thay `fashion_backend` bằng role JDBC hiện tại của nhóm. Role này cần tồn tại và có thông tin đăng nhập hợp lệ.

```sql
GRANT CONNECT ON DATABASE fashion_store TO fashion_backend;
GRANT USAGE ON SCHEMA public TO fashion_backend;
GRANT SELECT, UPDATE ON public.backend_store_state TO fashion_backend;
GRANT SELECT, INSERT, UPDATE ON public.users TO fashion_backend;
GRANT USAGE ON SEQUENCE public.users_id_seq TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_http_session,
    public.backend_http_session_attributes TO fashion_backend;
GRANT SELECT, INSERT ON public.backend_interaction_events TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_recommendation_records,
    public.backend_recommendation_purchases, public.backend_behavior_profiles TO fashion_backend;
GRANT SELECT ON public.products, public.product_types, public.colours,
    public.sizes, public.product_variants, public.product_images TO fashion_backend;
```

Xác nhận migration mới:

```sql
SELECT to_regclass('public.backend_recommendation_records') AS recommendations,
       to_regclass('public.backend_behavior_profiles') AS behavior,
       to_regclass('public.backend_recommendation_purchases') AS purchases;
SELECT state_revision FROM public.backend_store_state WHERE singleton;
```

Cả ba tên bảng phải có giá trị và truy vấn revision phải trả một dòng. Khi Java mới khởi động, hồ sơ hành vi, recommendation cũ và các đơn đã giao/đã thanh toán được backfill từ snapshot hiện hữu. Bảng mới có thể còn trống trước lần khởi động đó.

### Xác nhận catalog thật đã được import

```sql
SELECT count(*) AS source_articles FROM public.products;

SELECT count(*) AS source_sellable_articles
FROM public.products p
WHERE p.status = 'ACTIVE' AND EXISTS (
    SELECT 1 FROM public.product_variants v
    WHERE v.product_id = p.id AND v.is_active
      AND v.currency_code = 'VND' AND v.selling_price > 0 AND v.stock_quantity > 0
);
```

Nếu bảng nguồn chưa tồn tại hoặc catalog chưa có sản phẩm bán được, xử lý việc import catalog theo `database/README.md` trước khi kiểm thử mô hình. Giữ nguyên dữ liệu H&M đã import và dữ liệu giao dịch thực của cửa hàng. Catalog phía cửa hàng có thể ít hơn 105.542 article trong artifact vì sản phẩm ngừng bán hoặc hết kho. Tồn kho vận hành được cập nhật qua nghiệp vụ Java; bảng H&M quan hệ là dữ liệu nguồn khi import catalog vào ứng dụng.

## 3. Máy chủ database — khởi động Recommendation Service

Từ gốc repo. Nếu Java nằm ở máy khác, bind cổng vào IP riêng của database server.

**PowerShell:**

```powershell
$env:RECOMMENDATION_BIND_IP = '192.168.1.50'
$env:RECOMMENDATION_PORT = '8001'
docker compose -f deployment/recommendation/compose.yaml up -d --build --wait
docker compose -f deployment/recommendation/compose.yaml ps
Invoke-RestMethod 'http://192.168.1.50:8001/health'
```

**Linux:**

```bash
export RECOMMENDATION_BIND_IP=192.168.1.50
export RECOMMENDATION_PORT=8001
docker compose -f deployment/recommendation/compose.yaml up -d --build --wait
docker compose -f deployment/recommendation/compose.yaml ps
curl -fsS http://192.168.1.50:8001/health
```

Nếu Java chạy cùng host, đặt `RECOMMENDATION_BIND_IP=127.0.0.1` và kiểm tra `http://127.0.0.1:8001/health`. Compose này khởi động Python Recommendation Service độc lập và sử dụng model đã refit, đóng sẵn trong image từ 31,8 triệu giao dịch.

Kết quả mong đợi:

```json
{
  "status": "UP",
  "version": "1.3.0+2bb50226691f",
  "release": "hm-cohort-tuned-20261218-135017-045d16",
  "article_count": 105542,
  "cutoff": "2020-09-23",
  "algorithm": "cohort_tuned_full_pool_v1"
}
```

Xem log với `docker compose -f deployment/recommendation/compose.yaml logs -f recommendation`. Cấp quyền mạng cho máy Java truy cập PostgreSQL và cổng 8001 thông qua mạng riêng. Nếu nhóm dùng Tailscale, lấy IP máy chủ bằng `tailscale ip -4`. Với PostgreSQL, giữ cấu hình `pg_hba.conf` và `listen_addresses` giới hạn đúng role, database và IP máy Java.

## 4. Người chạy website — kết nối hai dịch vụ trên server

Kiểm tra đường truyền từ PowerShell trên máy Java:

```powershell
Test-NetConnection 192.168.1.50 -Port 5432
Test-NetConnection 192.168.1.50 -Port 8001
Invoke-RestMethod 'http://192.168.1.50:8001/health'
```

Hai phép thử TCP cần báo `TcpTestSucceeded=True`, health báo đúng release. Nếu PostgreSQL đã được nhóm sử dụng qua mạng, giữ thông tin kết nối JDBC và chính sách TLS hiện tại.

### Khởi động website bằng PowerShell 7

```powershell
java -version
python --version
$env:DB_URL = 'jdbc:postgresql://192.168.1.50:5432/fashion_store'
$env:DB_USER = 'fashion_backend'
$env:DB_PASSWORD = Read-Host 'PostgreSQL password' -MaskInput
$env:FASHION_RECOMMENDATION_PROVIDER = 'http'
$env:FASHION_RECOMMENDATION_URL = 'http://192.168.1.50:8001/v1/recommendations'
$env:FASHION_CATALOG_IMPORT_LIMIT = '105542'
python main.py --port 8080 --no-browser
```

### Khởi động website trên Linux

```bash
java -version
python3 --version
export DB_URL=jdbc:postgresql://192.168.1.50:5432/fashion_store
export DB_USER=fashion_backend
read -rsp 'PostgreSQL password: ' DB_PASSWORD; echo
export DB_PASSWORD
export FASHION_RECOMMENDATION_PROVIDER=http
export FASHION_RECOMMENDATION_URL=http://192.168.1.50:8001/v1/recommendations
export FASHION_CATALOG_IMPORT_LIMIT=105542
python3 main.py --port 8080 --no-browser
```

`main.py` build cả frontend và backend, dùng PostgreSQL hiện có, khởi động website và API ở cùng origin. Mở `http://127.0.0.1:8080/`. Lần import catalog lớn đầu tiên có thể lâu. Sau khi đã import đủ, bỏ `FASHION_CATALOG_IMPORT_LIMIT` khỏi môi trường ở các lần khởi động tiếp theo nếu không cần bổ sung article. Thêm `--lan` vào `main.py` khi muốn thành viên bên mạng riêng truy cập website từ máy khác; dùng IP máy chạy Java lúc mở browser.

Nếu launcher báo quá thời gian chờ catalog khi import dữ liệu lớn, có thể build rồi chạy JAR web trực tiếp bằng cùng các biến môi trường đã đặt. PowerShell:

```powershell
.\backend\mvnw.cmd -pl frontend -am -DskipTests package
java "-Duser.timezone=UTC" -jar frontend/target/fashion-store-web.jar --spring.profiles.active=postgres --server.address=127.0.0.1 --server.port=8080
```

Linux sử dụng `bash backend/mvnw -pl frontend -am -DskipTests package` và cùng lệnh `java`. Chờ catalog API có dữ liệu trước khi benchmark. Dùng một instance Java mới hoạt động trên database chia sẻ là cấu hình kiểm thử ưu tiên. Nếu cả hai máy cùng chạy Java, các cập nhật snapshot từ instance khác có thể làm mới cache và tăng độ trễ lượt đầu.

## 5. Kiểm thử chức năng thật

### Kiểm tra API và model version

Từ PowerShell trên máy truy cập website:

```powershell
$base = 'http://127.0.0.1:8080'
$catalog = Invoke-RestMethod "$base/api/v1/catalog/articles?limit=5"
$result = Invoke-RestMethod "$base/api/v1/recommendations/home?limit=12"
$result | Select-Object request_id, placement, model_version, fallback, fallback_reason
$result.items | ForEach-Object { $_.article | Select-Object article_id, title, purchasable }
```

Kết quả thành công của mô hình có `model_version=1.3.0+2bb50226691f`, `fallback=False` trong HOME khi model khỏe, đủ 12 sản phẩm nếu catalog có đủ và tất cả `purchasable=True`. Trong log Python trên server có các lượt `POST /v1/recommendations`. `PARTIAL_MODEL_COVERAGE` ở một số gợi ý liên quan/giỏ có thể đi cùng đúng phiên bản model; `rules-1.0` biểu thị luật dự phòng Java.

### Kiểm tra bằng website

1. Mở shop trong cửa sổ riêng tư để kiểm tra khách mới và các rail gợi ý.
2. Đăng ký/đăng nhập một tài khoản thử, mở sản phẩm, thêm vào giỏ và xem gợi ý giỏ hàng.
3. Tạo đơn thử qua checkout; dùng tài khoản quản lý hiện có để chuyển giao hàng sang trạng thái đã giao và xác nhận thanh toán qua quy trình nghiệp vụ. Gateway thanh toán/giao hàng hiện dùng chế độ mô phỏng. Nếu database thử chưa có quản lý, có thể bootstrap một quản lý bằng `FASHION_DEMO_SEED=true`, `FASHION_DEMO_ADMIN_EMAIL` và `FASHION_DEMO_ADMIN_PASSWORD` rồi tắt seed sau khi tạo tài khoản; sử dụng mật khẩu thử riêng. Các endpoint quản lý có trong `/openapi.yaml`.
4. Trong cùng browser sau khi đăng nhập, mở `/api/v1/recommendations/personalized?limit=12`, `/api/v1/recommendations/cart?limit=12` và `/api/v1/catalog/articles/ARTICLE_ID/related?limit=12` trên origin website. Thay `ARTICLE_ID` bằng ID đang bán. Kiểm tra không trùng ID và sản phẩm gốc/sản phẩm giỏ được loại đúng vị trí.
5. Chính sách HOME/PERSONALIZED dùng số ngày mua đã giao, đã thanh toán trong 365 ngày: 0 ngày → popularity, 1 ngày → repeat + popularity, từ 2 ngày khác nhau → hybrid. Nhiều đơn trong cùng ngày vẫn thuộc nhóm 1 ngày. H&M historical purchase được dùng để fit artifact; lịch sử cá nhân trên website đến từ đơn hàng của tài khoản thật. Thử route hybrid bằng tài khoản có lịch sử ở hai ngày mua khác nhau, hoặc dùng request synthetic riêng vào API Python trên server để kiểm tra thuật toán ngay. Không chỉnh sửa ngày đơn thật chỉ để thử route.

Ví dụ request synthetic trực tiếp vào Python (PowerShell trên server, thay URL theo địa chỉ bind). Đây là kiểm tra riêng thuật toán:

```powershell
$sample = @{
    request_id = 'hybrid-smoke'
    placement = 'HOME'
    candidates = @()
    limit = 4
    catalog = @{ eligible_product_ids = @('0111565001','0924243001','0918522001','0924243002','0923758001','0866731001') }
    signals = @{
        observed_on = '2020-09-23'
        purchases = @(
            @{ day = '2020-09-21'; product_ids = @('0111565001','0924243001') },
            @{ day = '2020-09-22'; product_ids = @('0918522001','0924243002') }
        )
    }
} | ConvertTo-Json -Depth 10 -Compress
Invoke-RestMethod 'http://192.168.1.50:8001/v1/recommendations' -Method Post -ContentType 'application/json' -Body $sample
```

Kỳ vọng `policy_route=hybrid`, model version đúng và kết quả thuộc các ID đủ điều kiện đã gửi. Markov chỉ đóng góp khi có cạnh hợp lệ trong pool.

### Xác nhận database ghi nhận recommendation và tracking

```sql
SELECT request_id, placement, component_version, cardinality(product_ids) AS items,
       fallback_reason, latency_millis, created_at
FROM public.backend_recommendation_records
ORDER BY created_at DESC LIMIT 20;

SELECT event_type, recommendation_request_id, product_id, occurred_at
FROM public.backend_interaction_events
WHERE recommendation_request_id IS NOT NULL
ORDER BY occurred_at DESC LIMIT 20;

SELECT customer_id,
       count(DISTINCT (placed_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date) AS purchase_days
FROM public.backend_recommendation_purchases
WHERE placed_at >= now() - interval '365 days'
GROUP BY customer_id;
```

`request_id` ở Java API cần xuất hiện trong bảng recommendation. Impression/click trên rail có thể gắn với cùng ID. Tại database, `latency_millis` ghi thời gian Java đến trước phần lưu kết quả; đo HTTP từ client bằng script dưới đây để lấy độ trễ đầu cuối.

## 6. Đo hiệu năng trên máy thật

Sau khi đã có catalog và API trả đúng model version, mở một terminal mới trên máy chạy website hoặc máy client. Trong gốc repo, chạy:

```sh
python deployment/recommendation/benchmark_live.py --base-url http://127.0.0.1:8080 --samples 32 --concurrency 1 4 8 --warmup 5 --output benchmark-live.json
```

Trên Linux có thể dùng `python3`. Nếu chạy từ máy của bạn bạn thông qua LAN/Tailscale, thay base URL bằng IP **máy chạy website Java** và cổng 8080. Script dùng Python chuẩn, đo endpoint HOME qua Java, ghi từng request và tổng hợp P50/P95, throughput, số HTTP/model thành công, số fallback, số kết quả hợp lệ. Các lượt warm-up được đo riêng vì lần đồng bộ catalog đầu chậm hơn. Mặc định kiểm tra đủ 12 sản phẩm; dùng `--limit` nhỏ hơn khi đang thử catalog rất nhỏ. Đây là benchmark cold-start công khai, còn kiểm thử nhóm mua hàng đã đăng nhập thực hiện như mục 5.

Mục tiêu nghiệm thu đề xuất cho các lượt warm: P95 đầu cuối ≤500 ms, tỷ lệ trả đúng model ≥99%, kết quả duy nhất và còn hàng. So sánh với [benchmark nội bộ](BENCHMARK.md) cùng quy mô và mức đồng thời, đồng thời kiểm tra cấu hình CPU/RAM, đường truyền và độ đầy catalog thực của server. Giữ file kết quả local hoặc chia sẻ trong nhóm.

### Kiểm thử khả năng phục hồi (trong thời gian kiểm thử riêng)

Trên database server, tạm dừng đúng dịch vụ recommendation:

```sh
docker compose -f deployment/recommendation/compose.yaml stop recommendation
```

Gọi HOME một lượt từ Java. Java cần trả được gợi ý dự phòng `rules-1.0` và lý do fallback. Khởi động lại:

```sh
docker compose -f deployment/recommendation/compose.yaml start recommendation
docker compose -f deployment/recommendation/compose.yaml ps
```

Chờ health của Python `UP`, gọi lại HOME. Java tự đồng bộ catalog khi service mất cache. Nếu nhiều request liên tiếp đã làm circuit breaker mở, đợi 30 giây rồi kiểm tra lại cùng phiên bản model. Với triển khai đang phục vụ người dùng, lên lịch riêng cho phép thử ngắt dịch vụ.

## 7. Dừng và cập nhật ở lần sau

- Dừng Java bằng Ctrl+C ở terminal `main.py` hoặc JAR.
- Dừng Python bằng `docker compose -f deployment/recommendation/compose.yaml down`. Compose này độc lập với database đang chạy.
- Khi chỉ thay đổi recommendation, pull nhánh đã cập nhật và chạy `python3 main.py --recommendation-only` trên máy Python. Khi thay đổi cả Java, khởi động lại web bằng `python3 main.py --no-browser` sau khi áp dụng migration mới nếu có.

Chỉ cần chia sẻ địa chỉ mạng riêng, tên database và role runtime phù hợp cho thành viên chạy Java. Truyền mật khẩu qua kênh riêng hoặc công cụ quản lý secret. Database server giữ nguyên nguồn dữ liệu cửa hàng; mô hình refit được đóng trong package và chạy trên CPU.

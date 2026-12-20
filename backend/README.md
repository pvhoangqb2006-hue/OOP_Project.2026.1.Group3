# Backend

Backend Spring Boot trong một module Maven, package gốc `group3`. 

Xem [bảng tiến độ backend](STATUS.md) để theo dõi các mục đã chạy được và phần còn thiếu.

## Cấu trúc

```text
backend/
├── src/main/java/group3/
│   ├── FashionStoreApplication.java
│   ├── configuration/       # application, persistence, integration, scheduling, security, demo
│   ├── presentation/
│   │   ├── http/            # controller theo nghiệp vụ, error, filter
│   │   ├── contract/        # request/response theo nghiệp vụ
│   │   └── console/         # main console để thử bằng bàn phím
│   ├── application/         # Use case: account, catalog, cart, order, profile, wishlist, tracking...
│   │   └── port/            # persistence, security, payment, shipping, recommendation
│   ├── domain/              # account, catalog, cart, order, profile, wishlist, tracking, recommendation...
│   ├── infrastructure/      # persistence/memory, security, payment, shipping, recommendation
│   └── shared/              # money, validation, exception, text, crypto, json
├── src/main/resources/
│   ├── application.properties
│   └── static/openapi.yaml  # hợp đồng API, phục vụ tại /openapi.yaml
├── src/test/java/group3/
│   ├── application/        # account, approval, cart, catalog, order, profile, tracking, wishlist...
│   ├── domain/             # promotion
│   ├── infrastructure/     # persistence/memory, recommendation
│   ├── presentation/       # http theo nghiệp vụ, hợp đồng OpenAPI và console
│   ├── shared/             # money, json
│   ├── integration/        # Spring context, luồng HTTP và luồng console tổng thể
│   └── support/            # fixture và HTTP test support dùng chung
├── tools/recommendation_stub.py  # dịch vụ gợi ý Python giả lập theo hợp đồng
├── pom.xml
├── mvnw
└── mvnw.cmd
```

Java 25, Spring Boot 4.1.1 và Spring Security do Spring Boot quản lý. Các class domain không phụ thuộc Spring/JPA/HTTP; service dùng constructor injection và port để truy cập adapter.

Thư mục test bám theo các tầng của `main`. Các kịch bản xuyên nhiều phần nằm trong `integration`,
còn dữ liệu và tiện ích kiểm thử dùng chung nằm trong `support`. Mỗi tính năng vẫn có file test riêng;
xem [bản đồ test và cách chạy từng nhóm](TESTING.md#cấu-trúc-thư-mục-test).

Quy tắc tra cứu nhanh: đối tượng nghiệp vụ ở `domain/<nghiệp_vụ>`, service điều phối ở `application/<nghiệp_vụ>`, controller ở `presentation/http`, request/response ở `presentation/contract`. Các DTO là từng record riêng với hậu tố `Request`/`Response`. `Repository` và `UnitOfWork` nằm ở `application/port/persistence`; adapter RAM nằm ở `infrastructure/persistence/memory`.

Bộ test bao gồm nghiệp vụ, HTTP, hợp đồng OpenAPI, console, phân quyền, rollback, chống trùng, đối soát và gọi thành phần gợi ý qua HTTP. Maven bật `-Xlint:all` khi biên dịch. `FashionStoreApplication` chạy ứng dụng web. `BackendConsole` chạy luồng console.

## Chạy và kiểm tra

Để chạy **main console với menu khách hàng/nhân viên/quản lý**, xem [hướng dẫn và danh sách test từng tính năng](TESTING.md).
Chạy `./run-console.ps1` trong PowerShell hoặc mở `presentation/console/BackendConsole.java` rồi chọn Run Java.
Chương trình console có dữ liệu mẫu riêng và gọi các service nghiệp vụ của backend.

Từ thư mục `backend/`, cài Java 25 và cấu hình `JAVA_HOME`:

```powershell
.\mvnw.cmd spring-boot:run
```

```powershell
.\mvnw.cmd clean verify
```

Linux và macOS dùng `./mvnw`. REST API chạy ở `http://localhost:8080`. Maven tạo file chạy backend `target/fashion-store-backend-exec.jar`. Xem [hướng dẫn frontend](../frontend/README.md) để mở demo web.

Profile mặc định **demo** lưu dữ liệu trong RAM. Để dùng PostgreSQL và mở giao diện trình duyệt, cấu hình kết nối rồi chạy `python main.py` ở gốc repo. Chế độ `--local-demo` của launcher dùng PostgreSQL mẫu trên Docker. Cả hai profile dùng gateway thanh toán và vận chuyển giả lập.

Không có tài khoản quản lý tự đăng nhập hoặc mật khẩu mặc định trong source. Để có catalog mẫu và manager demo, bật seed bằng biến môi trường trước khi chạy:

```powershell
$env:FASHION_DEMO_SEED = 'true'
$env:FASHION_DEMO_ADMIN_EMAIL = 'manager@example.test'
$env:FASHION_DEMO_ADMIN_PASSWORD = 'choose-a-local-demo-password'
.\mvnw.cmd spring-boot:run
```

Seed chỉ bật ở profile demo và yêu cầu cả email/password. Catalog seed được ghi rõ là dữ liệu synthetic.

## HTTP API

Hợp đồng đầy đủ nằm ở [`src/main/resources/static/openapi.yaml`](src/main/resources/static/openapi.yaml) và được phục vụ tại `http://localhost:8080/openapi.yaml`; có thể mở bằng Swagger Editor hoặc extension OpenAPI của VS Code. `OpenApiContractTests` đối chiếu file này với các controller, nên thêm hoặc đổi endpoint mà quên cập nhật tài liệu thì test sẽ báo lỗi.

Base path `/api/v1`, JSON `snake_case`, trường lạ bị từ chối. Lỗi trả `application/problem+json` với `code` và `request_id`.

| Nhóm | Endpoint | Ghi chú |
| --- | --- | --- |
| Phiên | `POST /session`, `POST /auth/register`, `/auth/login`, `/auth/logout` | Cookie phiên, CSRF, hồ sơ ẩn danh; login đổi session ID và gộp dữ liệu ẩn danh |
| Hồ sơ | `GET/PATCH /users/me`, `POST /users/me/password` | Đổi mật khẩu cần mật khẩu cũ, xong thì đổi session ID |
| Catalog | `GET /catalog/articles`, `/catalog/articles/{id}`, `/similar`, `/related`, `GET /catalog/categories` | Tìm `q`, lọc `category`, `brand`, `min_price`, `max_price`, `size`, `color`; sắp `sort`; phân trang cursor |
| Giỏ | `GET /cart`, `PUT/DELETE /cart/items/{sku_id}` | Dùng được cho khách ẩn danh; ETag/If-Match, Idempotency-Key |
| Đơn | `POST/GET /orders`, `GET /orders/{id}`, `POST /orders/{id}/payment`, `/cancel` | Danh sách có cursor; thanh toán lại trong thời hạn báo giá |
| Hoàn tiền | `POST /orders/{id}/refund-requests`, `GET /refund-requests` | Khách gửi và theo dõi yêu cầu |
| Yêu thích | `GET /favorites`, `POST/DELETE /favorites/{article_id}` | Dùng được cho khách ẩn danh |
| Sự kiện | `POST /events`, `POST /events/batch` | IMPRESSION, CLICK, VIEW; chống trùng theo `event_id` |
| Gợi ý | `GET /recommendations/home`, `/personalized`, `/cart` | Công khai, có `request_id` để gắn với sự kiện |
| Quản trị | `/admin/users`, `/admin/staff`, `/admin/products`, `/admin/categories`, `/admin/inventory`, `/admin/change-requests`, `/admin/vouchers`, `/admin/orders`, `/admin/payments/reconciliation`, `/admin/refund-requests`, `/admin/reports/sales` | Service kiểm tra vai trò nhân viên/quản lý ở từng thao tác |

Thay đổi sản phẩm, giá và tồn kho từ nhân viên trả HTTP 202 kèm yêu cầu thay đổi; quản lý duyệt qua `/admin/change-requests/{id}/approve`. Đường dẫn catalog giữ nguyên như trước (`/catalog/articles`), chỉ thêm tham số.

Bootstrap trả `csrf_token`; client giữ cookie qua browser hoặc cookie jar và gửi token bằng header `X-CSRF-TOKEN` cho mutation. Dùng token mới sau login/logout. `session_id` công khai trong JSON khác credential cookie. Bật `SESSION_COOKIE_SECURE=true` khi phục vụ qua HTTPS; cookie hồ sơ ẩn danh dùng cùng cấu hình này.

Nếu frontend dev chạy ở cổng khác trên cùng host, cấu hình `FASHION_WEB_ALLOWED_ORIGINS=http://localhost:5173` trước khi chạy backend và dùng `credentials: 'include'` ở frontend. Có thể khai báo nhiều origin cụ thể, cách nhau bằng dấu phẩy. Mặc định API dùng cùng origin. Khi frontend và backend ở hai site khác nhau, dùng proxy cùng origin để tương thích với cookie `SameSite=Lax`.

Checkout mẫu:

```json
{
  "expected_cart_revision": "1",
  "quote_token": "token-lay-tu-GET-cart",
  "address": {
    "receiver_name": "Demo buyer",
    "phone": "0901000003",
    "street": "Demo street",
    "city": "Ha Noi"
  },
  "payment_method": "COD"
}
```

Sau PUT/DELETE giỏ, gọi GET `/cart` để lấy quote hiện hành. Gửi nguyên giá trị header `ETag` hoặc trường `revision` qua `If-Match` khi sửa giỏ. `GET /cart` trả `Cache-Control: no-store` và dùng ETag mới khi cấp báo giá mới. Giá đổi hoặc quote hết hạn sẽ bị từ chối trước khi thu tiền. Khi một lượt thanh toán còn chờ kết quả, checkout trả `OPERATION_IN_PROGRESS` kể cả khi client đổi khóa hoặc báo giá. Sau khi thu tiền hoặc đối soát có kết quả, gửi lại cùng khóa và payload trả kết quả của lần checkout đầu tiên.

## Khách ẩn danh

Khi chưa đăng nhập, `POST /session` tạo hồ sơ ẩn danh, trả `profile_id` và đặt cookie `profile_token` (HttpOnly, SameSite=Lax, 30 ngày). Server chỉ lưu bản băm của token. Phiên hết hạn nhưng cookie còn thì lần bootstrap sau khôi phục đúng hồ sơ cũ.

Khách ẩn danh dùng được giỏ, danh sách yêu thích và gửi sự kiện; muốn lấy báo giá và đặt hàng thì phải đăng nhập. Khi đăng nhập, giỏ (cộng dồn, không vượt tồn kho và giới hạn 99), danh sách yêu thích và hồ sơ hành vi được gộp vào tài khoản, hồ sơ ẩn danh bị đánh dấu đã gộp và cookie bị xóa.

## Sự kiện và gợi ý

Client gửi IMPRESSION, CLICK, VIEW với `event_id` dạng UUID; gửi lại cùng nội dung trả `DUPLICATE`, cùng ID khác nội dung bị từ chối. FAVORITE, ADD_TO_CART, REMOVE_FROM_CART và PURCHASE do backend tự ghi khi nghiệp vụ thành công. Mỗi sự kiện cập nhật hồ sơ hành vi (danh mục, thương hiệu quan tâm và sản phẩm xem gần đây). Kho RAM giữ tối đa 5.000 sự kiện gần nhất.

Khi khách đăng nhập, hồ sơ hành vi, giỏ hàng và favorites được gộp vào tài khoản. Liên kết `mergedInto` của hồ sơ ẩn danh được lưu bền vững cùng trạng thái cửa hàng. Recommendation truy hồi sự kiện gốc từ tài khoản và mọi hồ sơ ẩn danh đã gộp vào tài khoản, kể cả sau khi đăng xuất hoặc khởi động lại backend. Các tương tác cá nhân giống loại, article và ngày được tính một lần khi tổng hợp tín hiệu.

Backend gọi thành phần gợi ý qua `RecommendationProvider`. Mặc định dùng bộ luật trong backend (`rules-1.0`). Để gọi dịch vụ Python:

```powershell
python tools/recommendation_stub.py --port 8001
$env:FASHION_RECOMMENDATION_PROVIDER = 'http'
.\mvnw.cmd spring-boot:run
```

| Thuộc tính | Mặc định | Ý nghĩa |
| --- | --- | --- |
| `fashion.recommendation.provider` | `rules` | `rules` hoặc `http` |
| `fashion.recommendation.url` | `http://localhost:8001/v1/recommendations` | Endpoint của dịch vụ |
| `fashion.recommendation.connect-timeout-ms` / `timeout-ms` | `300` / `800` | Thời gian chờ kết nối và tổng thời gian một lần gọi |
| `fashion.recommendation.catalog-sync-timeout-ms` | `2000` | Thời gian chờ lần đồng bộ catalog mới hoặc sau restart dịch vụ |
| `fashion.recommendation.supported-major-version` | `1` | Phiên bản chính của hợp đồng được chấp nhận |

Hợp đồng v1: backend gửi `POST` JSON gồm `request_id`, `placement`, `subject_id` (đã băm), `anchor`, `cart_product_ids`, `recent_product_ids`, `preferred_category_ids`, `preferred_brands`, `bought_together`, `candidates` (tối đa 200 sản phẩm đang bán, còn hàng) và `limit`. Dịch vụ trả `version`, `items` gồm `product_id`, `score`, `reason_code`, có thể kèm `fallback`, `fallback_reason`, `processing_ms`.

Backend chỉ nhận phản hồi tối đa 64 KB, kiểm tra phiên bản, kiểu và giá trị từng trường, bỏ sản phẩm không nằm trong danh sách ứng viên. Hết thời gian chờ, lỗi kết nối, phản hồi sai, khác phiên bản hoặc rỗng thì dùng bộ luật nội bộ và trả `fallback=true` cùng lý do; lỗi liên tiếp 3 lần thì tạm ngắt gọi trong 30 giây. Mỗi lần gợi ý được lưu lại để đối chiếu sự kiện (tối đa 1.000 bản ghi gần nhất). Stub Python có `--delay-ms`, `--contract-version` và `--fail` để thử các trường hợp này.

## Thanh toán và đối soát

Payment bị từ chối rõ ràng trả stock/voucher, giữ giỏ. Kết quả gateway không xác định giữ trạng thái PROCESSING/REFUNDING; không tự coi là thất bại hoặc charge với key mới. Bộ đối soát chạy định kỳ (`fashion.reconciliation.interval-ms`, mặc định 30 giây) cho các đơn chờ quá `fashion.reconciliation.grace-period-ms` (mặc định 2 phút): tra cứu gateway theo đúng idempotency key rồi xác nhận đơn, trả hàng hoặc hoàn tất hoàn tiền; gateway vẫn chưa trả lời rõ thì giữ nguyên để lần sau xử lý. Quản lý có thể chạy ngay bằng `POST /admin/payments/reconciliation`. Đặt `fashion.reconciliation.enabled=false` để tắt lịch chạy.

Mọi order hiện mang `mode=DEMO`; gateway thanh toán và vận chuyển đều là giả lập.

## Chưa làm

CI/CD triển khai, health/metrics, rate limiting, cache, kiểm thử tải và bộ kiểm thử trình duyệt tự động trong repo vẫn thuộc phần sau.

## PostgreSQL profile

Apply [migrations V004–V008](../database/README.md#backend-api-persistence)
to the target PostgreSQL database. Apply V001–V003 first if you want to import
the H&M catalog. V004–V008 also support a database without the catalog.

For a database hosted by another team member, use its reachable LAN or VPN
hostname in `DB_URL`. On the database host, set `listen_addresses` to the LAN
or VPN interface and allow the backend host, application database, and role in
`pg_hba.conf` and the firewall. Use `sslmode=verify-full` when TLS is configured,
with a hostname that matches the certificate and a trusted CA on the backend
host. Provide the password through the environment.
[PostgreSQL connection access](https://www.postgresql.org/docs/18/auth-pg-hba-conf.html)
[JDBC TLS configuration](https://jdbc.postgresql.org/documentation/ssl/)

From PowerShell 7 on the web host, run the storefront and its REST API:

```powershell
$env:DB_URL = 'jdbc:postgresql://db-host.example:5432/fashion_store'
$env:DB_USER = 'fashion_backend'
$env:DB_PASSWORD = Read-Host 'PostgreSQL password' -MaskInput
python main.py
```

From the repository root, build and run the backend with Java 25:

```bash
bash backend/mvnw -f backend/pom.xml package
export SPRING_PROFILES_ACTIVE=postgres
export DB_URL=jdbc:postgresql://db-host.example:5432/fashion_store
export DB_USER=fashion_backend
# Supply DB_PASSWORD through your environment or secret manager.
java -Duser.timezone=UTC -jar backend/target/fashion-store-backend-exec.jar
```

As the database owner, grant the runtime role access after running migrations:

```sql
GRANT CONNECT ON DATABASE fashion_store TO fashion_backend;
GRANT USAGE ON SCHEMA public TO fashion_backend;
GRANT SELECT, UPDATE ON public.backend_store_state TO fashion_backend;
GRANT SELECT, INSERT, UPDATE ON public.users TO fashion_backend;
GRANT USAGE ON SEQUENCE public.users_id_seq TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_http_session,
    public.backend_http_session_attributes TO fashion_backend;
GRANT SELECT, INSERT ON public.backend_interaction_events TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_recommendation_records TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_recommendation_purchases TO fashion_backend;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.backend_behavior_profiles TO fashion_backend;
```

The packaged CPU recommendation service, its deployment Compose file and the verified refit artifact are in [deployment/recommendation](../deployment/recommendation/README.md). The Java HTTP provider automatically reuses the versioned catalog cache and resends it when the service restarts. PostgreSQL stores each recommendation request separately, so recording recommendations does not rewrite the whole store state.

For the optional catalog import, also grant `SELECT` on `products`,
`product_types`, `colours`, `sizes`, `product_variants`, and `product_images`
in the `public` schema. Keep read access to `products`, `product_types` and
`product_variants` after import. For H&M navigation, keep `staging_articles`
available and grant the backend account read access to the classification
columns. An index helps when browsing a subset of a large import.

```sql
GRANT SELECT (article_id, index_group_name, index_name, graphical_appearance_name)
ON public.staging_articles TO fashion_backend;
CREATE INDEX IF NOT EXISTS staging_articles_article_id_idx
ON public.staging_articles (article_id);
```

- Set `FASHION_CATALOG_IMPORT_LIMIT` to the number of initial source articles
  to select at startup, for example `1000` for local development. The import
  also includes all active sibling articles with the same `product_code` and
  active, positively priced VND variants, so the product detail page can offer
  their colors. Each article must have one price shared by those variants.
  The API preserves article IDs and SKUs. On future starts, including when the
  limit is omitted, existing imported product families are completed using the
  same source-table read grants, while edits made through the backend are preserved.
- The importer uses full HTTP(S) URLs in `product_images.image_path` directly.
  For dataset files stored as relative paths, set `FASHION_CATALOG_IMAGE_BASE_URL`
  to the browser-accessible HTTP(S) directory serving those files.
  Image order follows `display_order`; the first image is the thumbnail.
  Restart with catalog import enabled to fill missing images for already
  imported products within the import limit. Products with an existing
  gallery keep it.
- To share local H&M photos over LAN or Tailscale Funnel, set
  `FASHION_CATALOG_IMAGE_DIRECTORY` to the absolute path of the dataset's
  `images` directory. Keep `FASHION_CATALOG_IMAGE_BASE_URL` equal to the
  original import prefix, for example `http://127.0.0.1:8000/`. The storefront
  and public API translate matching URLs such as `images/010/0108775015.jpg`
  to `/api/v1/catalog/images/0108775015.jpg` on the web server. Product lists
  use `?thumbnail=true`. Only the storefront port needs forwarding. Existing
  catalog records and external image URLs stay unchanged.
- Set `FASHION_DEMO_SEED=true`, `FASHION_DEMO_ADMIN_EMAIL`, and
  `FASHION_DEMO_ADMIN_PASSWORD` to bootstrap a manager. In the PostgreSQL
  profile this creates only the manager, and a restart with the same email
  preserves the existing credentials. Turn off seeding after setup.

The OpenAPI contract at `/openapi.yaml` documents routes such as
`GET /api/v1/catalog/articles`, `POST /api/v1/auth/register`, and
`GET /api/v1/users/me`. Those routes use PostgreSQL under this profile.
The default `demo` profile still uses memory.

V005 stores one row per backend account in `public.users`. The application
reads the email, password hash, role, and status from that table at sign-in.
The existing numeric primary key remains in place. `backend_user_id` links
each row to the stable UUID used by orders and other application records.
The backend backfills existing PostgreSQL accounts from V004 at startup.
If an unrelated SQL account already uses a backfill email, resolve the
collision before retrying the upgrade so both identities are preserved.

V006 stores HTTP sessions and their attributes in PostgreSQL. Clients can
reuse a valid `FASHION_SESSION` cookie after backend restarts on the same
web origin. The idle timeout is 30 minutes and the absolute lifetime is 24
hours. The first deployment of V006 requires users with old in-memory browser
sessions to sign in again.

The backend writes client and server events to `public.backend_interaction_events`.
The event API reads that table to recognize retries, and recommendations
read the user's persisted behavior profile. The backend moves existing
events out of the V004 snapshot on startup. PostgreSQL retains event
history beyond the demo store's in-memory limit.

V004 keeps the serialized domain graph for carts, orders, behavior profiles,
and other records that reference accounts. Account and interaction changes
commit with the graph under the state row lock. Update account data through
the application so both stores stay in sync. The graph is loaded as a unit,
so this profile is intended for development and small catalogs. Payment and
shipping use the existing simulated gateways.
The relational H&M tables supply the initial catalog. Subsequent store changes
are saved in the backend state.

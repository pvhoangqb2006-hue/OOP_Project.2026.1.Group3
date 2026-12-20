# Fashion E-Commerce Web with a Recommendation System

A fashion e-commerce platform with an integrated recommendation system, designed around a Java backend, a PostgreSQL database, and an independent recommendation component.

## Cập nhật server đang chạy PostgreSQL và web

Nếu Java đang gọi dịch vụ Python trên cùng máy, sau khi pull chỉ cần chạy lệnh sau ở gốc repo để cập nhật recommendation. Giữ nguyên tiến trình Java đang phục vụ web.

```sh
python3 main.py --recommendation-only
```

Khi khởi động cả web, dùng `python3 main.py --no-browser`. Launcher dùng lại biến môi trường hiện có hoặc đọc `.env` ở gốc repo theo [mẫu cấu hình](.env.example). Launcher tự kiểm tra và cập nhật container local khi cần. Máy cần JDK 25, Python 3, Docker Compose v2 trở lên và database đã áp dụng V008. Xem [hướng dẫn cấu hình một hoặc hai máy](deployment/recommendation/README.md). Trên Windows có thể dùng `python` thay cho `python3`.

## Chạy cửa hàng trên trình duyệt

Cài JDK 25 rồi chạy từ gốc repo.

```sh
java frontend/src/main/java/group3/web/demo.java
```

Demo mở cửa hàng ở [http://127.0.0.1:8080](http://127.0.0.1:8080) với dữ liệu mẫu trong bộ nhớ. Nếu cổng đã được sử dụng, launcher chọn cổng trống rồi in URL trong terminal. Chọn **Fashion Store Web Demo** trong VS Code hoặc dùng `python main.py --local-demo` để khởi động cùng chế độ.

Để chia sẻ cửa hàng qua LAN hoặc Tailscale, thêm `--lan` vào lệnh chạy (`java frontend/src/main/java/group3/web/demo.java --lan` hoặc `python main.py --local-demo --lan`), hoặc chọn **Fashion Store Web Demo (LAN)** trong VS Code. Máy khác truy cập `http://<IP-máy-chủ>:8080` (dùng cổng thực tế được in trong terminal). Xem [hướng dẫn kết nối LAN](frontend/README.md#kết-nối-qua-lan-hoặc-tailscale).

Để mở thẳng một màn hình với dữ liệu mẫu, chạy `java frontend/src/main/java/group3/web/WebPreview.java product` hoặc chọn **Fashion Store Web Preview** trong VS Code. [Hướng dẫn frontend](frontend/README.md) liệt kê các màn hình và tùy chọn chạy.

Thêm `--postgres` vào lệnh chạy demo và mở Docker nếu cần dữ liệu mẫu lưu trên PostgreSQL. Để dùng PostgreSQL có sẵn, đặt `DB_URL` (JDBC), `DB_USER` và `DB_PASSWORD` rồi chạy `python main.py`. Xem [hướng dẫn backend](backend/README.md#postgresql-profile) để áp dụng migration và cấu hình nhập catalog. Hợp đồng API nằm tại `/openapi.yaml`.

Giao diện trình duyệt dùng Spring MVC với mã trong `frontend/src/main/java/group3/web` và template Thymeleaf trong `frontend/src/main/resources/templates`. Trình duyệt có thể tìm sản phẩm, quản lý giỏ hàng, đặt đơn và cập nhật tài khoản khi tắt JavaScript. Thanh toán và giao hàng trong demo dùng gateway giả lập.

The four-person team works in [backend/](backend/README.md), [frontend/](frontend/README.md), and [database/](database/README.md). Backend design documents live in [backend/backend-design/](backend/backend-design/README.md); shared diagrams and documentation live in [docs/](docs/README.md).

---

## Table of Contents

- [Introduction](#introduction)
- [Goals](#goals)
- [Features](#features)
- [System Architecture](#system-architecture)
- [Core Components](#core-components)
- [System Flows](#system-flows)
- [Recommendation Component](#recommendation-component)
- [Planned API](#planned-api)
- [Project Structure](#project-structure)
- [Development Roadmap](#development-roadmap)
- [Team Responsibilities](#team-responsibilities)
- [Testing](#testing)
- [Security and Operations](#security-and-operations)
- [Development Conventions](#development-conventions)
- [License](#license)

---

## Introduction

Fashion E-Commerce Web with a Recommendation System is an e-commerce application focused on fashion products. In addition to standard shopping features, the system provides relevant content based on the user's context and behavior.

The project follows a modular design to ensure that it is:

- Easy to develop and test in independent parts.
- Easy to extend or replace at the component level.
- Able to keep e-commerce business logic separate from the recommendation component.
- Able to fall back gracefully when the recommendation component is unavailable.
- Ready to scale after the first stable release.

---

## Goals

### Product goals

- Provide a complete fashion browsing and shopping experience.
- Help users find products quickly through search, filtering, and sorting.
- Display relevant product collections across different areas of the website.
- Record user behavior to evaluate and improve the experience.
- Support both anonymous visitors and authenticated users.

### Technical goals

- Apply OOP principles and clear separation of responsibilities in the backend.
- Manage the database through migrations and data-integrity constraints.
- Allow the frontend to communicate only with the Java backend's public API.
- Access the recommendation component through a stable contract.
- Trace important requests through request IDs.
- Provide logging, health checks, metrics, and fallback behavior.

---

## Features

### Catalog

- Browse product lists and product details.
- Search by keyword.
- Filter by category, price range, and status.
- Sort and paginate on the server.
- Display product variants.

### Accounts

- Register and sign in.
- Create anonymous browsing sessions.
- Manage basic user information.
- Merge anonymous session data after sign-in.

### Shopping

- Add or remove favorite products.
- Add, update, and remove cart items.
- Manage item quantities.
- Create and track orders.

### Recommendations

- Recommended content on the home page.
- Related products on product-detail pages.
- Personalized content when sufficient context is available.
- Cart-aware recommendations.
- Fallback results when the recommendation component is unavailable.

### Behavior tracking

- Impression.
- Click.
- View and dwell time.
- Favorite.
- Add/remove cart.
- Purchase.

---

## System Architecture

```mermaid
flowchart LR
    CLIENT[Web Client] -->|HTTPS / JSON| API[Java Backend]
    API --> AUTH[Identity & Security]
    API --> CATALOG[Catalog]
    API --> COMMERCE[Cart & Order]
    API --> REC[Recommendation Orchestrator]
    API --> DB[(PostgreSQL)]
    API --> CACHE[(Cache)]
    REC --> PACKAGE[Recommendation Component]
```

### Communication rules

```text
Frontend → Java Backend → Recommendation Component
                         → PostgreSQL
                         → Cache
```

The following direct connections are not allowed:

```text
Frontend → Database
Frontend → Recommendation Component
Recommendation Component → User Interface
```

The Java backend is the frontend's single entry point and applies business rules before returning data.

---

## Core Components

### Java backend

The backend is configured with Java 25, Spring Boot 4.1.1, and Spring Security. Its planned responsibilities are:

- The public REST API.
- Authentication and authorization.
- Catalog, favorites, cart, and orders.
- Event collection.
- Recommendation request orchestration.
- Product validity and availability checks.
- Caching, fallback behavior, and auditing.
- Logging, metrics, and health checks.

The backend has a single Maven module and one short Java root package:

```text
backend/src/main/java/group3/
├── FashionStoreApplication.java
├── configuration/           # application, persistence, integration, security, demo
├── presentation/
│   ├── http/                # HTTP controllers, errors, filters by responsibility
│   └── contract/            # Request/response records by business feature
├── application/             # Use cases by business feature
│   └── port/                # Persistence, identity, payment and shipping contracts
├── domain/                  # Account, catalog, cart, order and related business objects
├── infrastructure/
└── shared/
```

Tests live under `backend/src/test/java/group3/`. The packages shown above contain implemented classes; see the [package map](backend/backend-design/10-package-structure.md) for the structure introduced on 29/10/2026. Create additional packages only when implementing classes that need them. Do not pre-create empty layers or feature modules. Keep all application classes under `group3` so Spring can discover them.

Core principles:

- Controllers do not contain business logic.
- The domain layer does not depend on HTTP or database frameworks.
- Persistence and external services are accessed through interfaces.
- Database entities are not returned directly through the public API.
- Every module has a clear and limited responsibility.

### PostgreSQL

PostgreSQL is the system of record for business data, including:

- Users and sessions.
- Products, categories, and variants.
- Interaction events.
- Favorites and carts.
- Orders and order items.
- Recommendation requests required for auditing.

Database schema changes are managed through migrations. Data imports must be safely repeatable and must not create duplicate records.

### Frontend

The frontend is responsible for:

- Rendering data returned by the Java backend.
- Managing user-interface state.
- Sending events at the appropriate time.
- Providing loading, empty, and error states.
- Avoiding local files as the official store for business data.
- Avoiding freely supplied URL identifiers as a substitute for authentication.

---

## System Flows

### Product browsing

```text
User opens the catalog
→ Frontend calls the Product API
→ Backend queries PostgreSQL
→ Backend returns paginated data
→ Frontend renders the products
```

### Event collection

```text
User performs an action
→ Frontend creates an event ID
→ Java backend validates the request
→ Backend validates the session, user, and product
→ Backend stores the event idempotently
→ Backend acknowledges the event
```

### Recommendation request

```text
Frontend sends a request
→ Java backend identifies the user/session context
→ Recommendation orchestrator invokes the packaged component
→ Backend validates products and applies business rules
→ Backend records the request for auditing
→ Backend returns the product list
→ Frontend sends impressions/clicks with the request ID
```

### Checkout

```text
User confirms the cart
→ Backend validates products and quantities
→ Backend creates the order in a transaction
→ Backend updates the related state
→ Backend records a purchase event
→ Backend returns the result
```

---

## Recommendation Component

The Java backend communicates with the component only through an abstraction:

```java
public interface RecommendationProvider {
    RecommendationResult recommend(RecommendationContext context);
}
```

The backend supports a rule-based provider and an HTTP recommendation service. The packaged cohort-tuned H&M CPU service is available in [deployment/recommendation](deployment/recommendation/README.md).

### High-level integration contract

The backend supplies the required context and the requested result limit. The component returns:

- The component version.
- A ranked list of product IDs.
- A score or priority order.
- A reason code suitable for display or auditing.
- Fallback information when applicable.
- Processing time.

Complete product metadata remains the responsibility of the Java backend and is loaded from the database. The recommendation component does not replace the catalog service.

### Integration status

| Item | Status |
| --- | --- |
| Java integration interface | Implemented |
| Mock provider | Implemented |
| Packaged recommendation component | Verified refit release |
| Integration tests | Java, Python and PostgreSQL |
| Production deployment | Not deployed |

Apply database migration V007 and follow the recommendation deployment guide to run alongside an existing PostgreSQL server.

---

## Planned API

OpenAPI will be the official contract between the frontend and backend. This section lists planned feature endpoints; consult [the backend README](backend/README.md#http-api-đã-tích-hợp) for the implemented subset and actual paths.

### Identity

```http
POST /api/v1/auth/register
POST /api/v1/auth/login
POST /api/v1/auth/refresh
POST /api/v1/sessions/anonymous
GET  /api/v1/users/me
```

### Catalog

```http
GET /api/v1/products
GET /api/v1/products/{productId}
GET /api/v1/products/{productId}/related
GET /api/v1/categories
```

### Events

```http
POST /api/v1/events
POST /api/v1/events/batch
```

### Recommendations

```http
GET /api/v1/recommendations/home
GET /api/v1/recommendations/personalized
GET /api/v1/recommendations/cart
```

### Favorites, cart, and orders

```http
GET    /api/v1/favorites
POST   /api/v1/favorites/{productId}
DELETE /api/v1/favorites/{productId}

GET    /api/v1/cart
POST   /api/v1/cart/items
PATCH  /api/v1/cart/items/{itemId}
DELETE /api/v1/cart/items/{itemId}

POST /api/v1/orders
GET  /api/v1/orders/{orderId}
```

### Operations

```http
GET /actuator/health
GET /actuator/prometheus
```

---

## Project Structure

Current structure (generated build output omitted):

```text
fashion-ecommerce/
├── backend/
│   ├── backend-design/           # Backend architecture, contracts and acceptance criteria
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/group3/      # Application source
│   │   │   └── resources/       # Spring configuration
│   │   └── test/java/group3/     # Java unit and integration tests
│   ├── pom.xml
│   ├── mvnw
│   ├── mvnw.cmd
│   ├── .mvn/                    # Maven wrapper configuration
│   └── README.md
├── frontend/                    # Maven web module
│   ├── src/main/java/group3/web/
│   ├── src/main/resources/      # Thymeleaf templates and browser assets
│   └── pom.xml
├── database/                    # SQL, migrations and seed scripts when implemented
├── docs/                        # Shared documentation, use-case diagram and Astah source
├── .gitignore
├── pom.xml                      # Maven reactor for backend and frontend
└── README.md
```

Keep folders only when they contain useful source, assets, or documentation. The verified serving package and its compact refit artifact are maintained in `deployment/recommendation/` for reproducible deployment. Training notebooks, raw datasets and experimental artifacts remain private.

Large artifacts, datasets, credentials, and temporary files must not be committed directly to Git.

From the repository root, run the backend on Windows:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Run the existing backend tests:

```powershell
cd backend
.\mvnw.cmd clean test
```

On Linux and macOS, use `./mvnw` inside `backend/` for the REST service. From the repository root, run `.\backend\mvnw.cmd clean verify` on Windows or `./backend/mvnw clean verify` on Linux and macOS to build and test both Maven modules. The frontend packages the storefront and REST API together as `frontend/target/fashion-store-web.jar`. [Frontend guide](frontend/README.md)

---

## Development Roadmap

### Phase 1 — Contracts and foundation

- Finalize scope and acceptance criteria.
- Finalize the data schema, event schema, and OpenAPI contract.
- Initialize Spring Boot and the module structure.
- Design the database and migrations.
- Prepare the frontend against a mock API.
- Create a mock recommendation provider.

### Phase 2 — Vertical slice

```text
Catalog
→ Anonymous session
→ Event tracking
→ Mock recommendation
→ Frontend display
→ Integration test
```

The goal of this phase is to deliver an end-to-end working system without depending on the unfinished component.

### Phase 3 — E-commerce domain

- Authentication and user profiles.
- Favorites.
- Cart and quantities.
- Checkout and orders.
- Purchase events.

### Phase 4 — Recommendation integration

- Receive the released package.
- Verify its version and checksum.
- Connect it through `RecommendationProvider`.
- Add timeouts, circuit breaking, and fallback behavior.
- Run contract, performance, and failure tests.
- Deploy it in a controlled environment before activation.

### Phase 5 — Finalization

- Security review.
- Caching and query optimization.
- Logging, metrics, and dashboards.
- End-to-end and load testing.
- Docker and CI/CD.
- Release candidate.

### Parallel workstreams

```text
Database: ERD → migrations → seed/import → tuning
Backend: bootstrap → catalog/auth/events → commerce → integration
Frontend: wireframes → mock API → pages → tracking → E2E
Recommendation: private development → package → compatibility test
```

The workstreams synchronize at the contract, vertical-slice, package-integration, and release gates.

---

## Team Responsibilities

| Role | Main responsibilities |
| --- | --- |
| Team Lead / Backend Developer | Architecture, contracts, backend features and integration, reviews, and release decisions; works in `backend/` |
| Backend Developer | Owns agreed backend features, REST API, persistence, security, and tests; works in `backend/` |
| Database Developer | PostgreSQL, schema, migrations, seed/import, constraints, and query tuning; works in `database/` and coordinates persistence changes with backend developers |
| Frontend Developer | UI, API client, event tracking, and browser tests; works in `frontend/` |

The two backend developers divide work by feature rather than assigning all controllers to one person and all services to the other. Each developer implements and tests their feature across the required classes; the lead reviews shared contracts. Each team member tests their own changes.

The recommendation component is developed separately and is delivered only as a verified package or service.

---

## Testing

### Backend

Java tests live in `backend/src/test/java/group3/`: domain/application regressions, HTTP session/CSRF/ownership flows, and application-context startup. PostgreSQL/model/E2E benchmarks below remain planned as their corresponding adapters are implemented.

- Unit tests for domain and application services.
- Repository and migration tests with PostgreSQL Testcontainers.
- Authentication and authorization tests.
- Event idempotency tests.
- Transaction tests for checkout.
- Contract tests against mock and packaged recommendation components.
- Failure tests for unavailable or timed-out dependencies.

### Frontend

- Search, filtering, sorting, and pagination.
- Anonymous and authenticated sessions.
- Impression, click, view, and purchase tracking.
- Favorites, cart, and checkout.
- Loading, error, empty, and fallback states.

### End-to-end

```text
Open the website
→ Create a session
→ Browse products
→ View recommended content
→ Open a product
→ Add it to the cart
→ Check out
→ Record the event
```

### Release gates

- Migrations can build a clean database.
- The public API matches the OpenAPI contract.
- The system never returns nonexistent or unavailable products.
- A recommendation component with an incompatible version must be rejected.
- Dependency failures trigger controlled fallback behavior.
- Released artifacts contain no credentials or private data.

---

## Security and Operations

### Security

- Load secrets from the environment or a secret manager.
- Rotate any credential that has previously been exposed.
- Never expose source code, configuration, or artifacts through static routes.
- Apply authentication, authorization, CORS, and rate limiting.
- Never log passwords, tokens, or sensitive data.
- Validate input and encode displayed data.

### Observability

- API latency and error rate.
- Database latency and connection usage.
- Event-ingestion rate.
- Recommendation latency, availability, and fallback rate.
- Empty-result rate.
- Business conversions associated with recommendation requests.

---

## Development Conventions

### Git workflow

```text
feature/backend-*
feature/database-*
feature/frontend-*
integration/recommendation-*
```

### Definition of Done

A task is complete when:

- The code has been reviewed.
- Automated tests pass.
- Related documentation and contracts are updated.
- No secret or machine-specific path is included.
- Appropriate error handling and logging are present.
- Integration with upstream and downstream components has been verified.

---

## License

To be determined. A suitable license will be selected before the project is publicly released.

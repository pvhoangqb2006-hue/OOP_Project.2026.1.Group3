# Java 25 catalog controller

Runnable Spring Boot 4.1.1 REST API for the existing `fashion_store` PostgreSQL
schema. All application files are contained in this directory. The existing
`main/` application and the database schema/data are not modified.

The controller covers catalog browsing and inventory reads. Accounts, carts,
checkout, and recommendations remain separate application features. It serves
active, image-backed products with at least one active variant. By default,
sold-out products remain visible; `inStock=true` requires available inventory.

## Run from the repository root

Requirements: Java 25 and an existing PostgreSQL role/password that can select
from the catalog tables. The repository's Maven wrapper downloads dependencies.

```bash
export DB_URL='jdbc:postgresql://localhost:5432/fashion_store'
export DB_USER='baolg'
read -r -s -p 'PostgreSQL password: ' DB_PASSWORD
export DB_PASSWORD
export FASHION_MEDIA_ROOT='/home/baolg/Projects/Datasets/h-and-m-personalized-fashion-recommendations'
./main/mvnw -B -ntp -f database/java-controller/pom.xml spring-boot:run
```

The API listens at `http://127.0.0.1:8081`. Optional `API_PORT` and `API_HOST`
environment variables override the binding. A `.env` file is not loaded
automatically; export the variables in the shell or configure your IDE.

JDBC uses TCP authentication. Successful `psql` access through the local Unix
socket does not establish that the same role can connect through TCP without a
password. Supply the role's existing credentials; this module does not create
roles or change passwords or PostgreSQL authentication settings.

To build and run the executable JAR:

```bash
./main/mvnw -B -ntp -f database/java-controller/pom.xml package
java -jar database/java-controller/target/fashion-store-catalog-api-0.0.1-SNAPSHOT.jar
```

## Endpoints

| Method/path | Response |
| --- | --- |
| `GET /api/v1/products` | Paginated products, filtered variant price range/stock, thumbnail URL |
| `GET /api/v1/products/{id}` | Product, active variants including sold-out sizes, ordered image URLs |
| `GET /api/v1/products/by-article/{articleId}` | Product lookup using the ten-character source ID |
| `GET /api/v1/products/{id}/variants` | Active sizes, SKUs, `BigDecimal` prices, currency, available stock |
| `GET /api/v1/products/{productId}/images/{imageId}` | JPEG/PNG file with caching headers |
| `GET /api/v1/product-types` | Product type/group lookup records |
| `GET /api/v1/colours` | Colour lookup records |

Example requests:

```bash
curl 'http://127.0.0.1:8081/api/v1/products?page=0&size=20&inStock=true&sort=PRICE_ASC'
curl 'http://127.0.0.1:8081/api/v1/products?q=top&minPrice=100000&maxPrice=300000'
curl 'http://127.0.0.1:8081/api/v1/products/by-article/0108775015'
curl 'http://127.0.0.1:8081/api/v1/product-types'
```

List parameters:

| Parameter | Default/limits |
| --- | --- |
| `page` | 0; allowed 0–10000 |
| `size` | 20; allowed 1–100 |
| `q` | Literal, case-insensitive substring of name; at most 100 characters |
| `productTypeId`, `colourId` | Optional positive internal lookup IDs |
| `minPrice`, `maxPrice` | Optional nonnegative decimal amounts; min must not exceed max |
| `currency` | VND; three-letter code, normalized to uppercase |
| `inStock` | false |
| `sort` | NEWEST, NAME_ASC, PRICE_ASC, PRICE_DESC |

List prices and stock are aggregated from variants matching **all** supplied
currency, price, and stock filters. Price sorting uses the lowest matching
variant price, with a stable internal-ID tie breaker. Detail responses include
all active variants and each variant's currency. Article IDs remain strings;
internal PostgreSQL bigint IDs map to Java long. Clients should read prices as
decimal values rather than converting through floating-point calculations.

Missing/hidden products return 404, malformed input returns 400, unavailable
image storage or database connections return 503. SQL and filesystem details
are not included in public errors. A valid image ID must belong to the requested
visible product. Path traversal, absolute stored paths, and symlinks escaping
the configured media root are rejected. Image records may still return 404 if
their backing files were removed from disk.

## Structure and integration

- `CatalogController`: HTTP parameters and responses.
- `CatalogService`: validation of identifiers, read transactions, pagination,
  visibility, and image-file resolution.
- `CatalogRepository`: PostgreSQL queries using bound named parameters.
- `CatalogDtos`: API records; database entities and source filesystem paths are
  not returned directly.
- `CatalogQuery`: bounded filters and a fixed SQL sort allowlist.
- `CatalogExceptionHandler`: structured Problem Detail errors.

The pool is read-only; service methods use read-only repeatable-read transactions.
The application does not run migrations or seed SQL. Passwords come from the
environment. It contains no stock-changing, account, or order mutation endpoint.

To integrate into `main/`, copy the Java package into
`main/src/main/java/oop/group3/main/catalog/`, excluding `CatalogApiApplication`.
`MainApplication` already scans this child package. Add the JDBC starter and
PostgreSQL driver dependencies from this module's POM, and configure the data
source and media-root properties in the existing application. Use the web MVC
starter if it is not already present. Use a separate write-capable data source
or change the pool policy when implementing authenticated checkout later.

The framework's [Spring JDBC documentation](https://docs.spring.io/spring-framework/reference/data-access/jdbc/core.html)
describes the named-parameter API, and the [Spring Boot MVC tutorial](https://docs.spring.io/spring-boot/4.1/tutorial/first-application/index.html)
documents the web starter used here.

## Verification

```bash
bash database/java-controller/scripts/test-postgres.sh
```

The script starts a disposable PostgreSQL 18 cluster on port 55439, applies the
catalog schema migrations, and exercises the actual HTTP server with fixtures.
The test database is named `fashion_store_controller_test`; the test refuses to
write fixtures into any other database. The script shuts down and deletes only
its own temporary cluster. It never connects to the real `fashion_store`.
Override `PG_BIN` or `TEST_PG_PORT` if needed.

Without `TEST_DB_URL`, normal Maven builds run the query unit tests and skip the
PostgreSQL HTTP integration class. The disposable-server script enables the
complete integration suite. Test results are in `target/surefire-reports/`.

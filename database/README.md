# Database

PostgreSQL 18 schema and H&M import tools for the Java fashion store.

The runnable Java 25 catalog REST controller and its PostgreSQL tests are in
[`java-controller/`](java-controller/README.md). It serves products, variants,
lookups, and images using the existing database, with environment-based JDBC
credentials. See that module's README for build and integration instructions.

- `migrations/V001__create_fashion_store.sql`: catalog, historical data, accounts,
  carts, orders, recommendations, events, and timestamp triggers.
- `migrations/V002__complete_history_constraints.sql`: validated history foreign
  keys and indexes. Both migrations are required for the final schema.
- `migrations/V003__retain_history_for_removed_products.sql`: retains original
  article IDs in purchase history when catalog items are explicitly removed.
- `migrations/V004__persist_backend_store.sql`: transactional backend snapshot.
- `migrations/V005__persist_backend_users.sql`: relational backend account rows.
- `migrations/V006__persist_backend_sessions_and_events.sql`: durable HTTP sessions and interactions.
- `migrations/V007__realtime_recommendations.sql`: revision-validated recommendation cache, durable recommendation records, per-owner behavior profiles and purchase read projection.
- `migrations/V008__confirmed_purchase_recommendations.sql`: distinguish confirmed personal purchase history from paid, delivered sales.
- `import-from-staging.sql`: atomic, checksum-tracked import of products, dataset
  customers, and historical purchases from the existing raw staging tables.
- `import-images.py`: imports relative image paths, not image bytes.
- `verify-fashion-store.sql`: checks import counts and schema behavior; test rows
  are rolled back. Identity sequences may advance during verification.
- `seed/mock-catalog.sql`: synthetic category-based sizes, VND prices, stock,
  activation, and removal of imageless catalog products while preserving history.
- `verify-mock-catalog.sql`: read-only mock inventory and history reconciliation.
- `create-staging-articles.sql` and `import-staging-data.sql`: raw staging setup.
- `products-example.sql`: earlier standalone teaching example; do not run it
  against the new schema.

## Initial setup

Set `DATABASE_URL` to your local PostgreSQL connection string. Keep credentials out
of Git. Run psql as a database role that owns the application tables.

1. Populate the three raw staging tables using the staging scripts. They are not
   changed by the application migrations or typed imports.
2. Apply `V001` once:

   ```bash
   psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/migrations/V001__create_fashion_store.sql
   ```

3. Obtain SHA-256 values for `articles.csv`, `customers.csv`, and
   `transactions_train.csv` with `sha256sum`. Supply their values to the import:

   ```bash
   psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 \
     -v articles_sha=ARTICLES_SHA256 \
     -v customers_sha=CUSTOMERS_SHA256 \
     -v transactions_sha=TRANSACTIONS_SHA256 \
     -f database/import-from-staging.sql
   ```

   These checksums identify the files originally loaded into staging. If staging
   was edited independently, reload it from the identified files before importing.
   The loader expects this dataset release: 105,542 articles, 1,371,980 profiles,
   and 31,788,324 historical purchases. A completed source checksum is skipped;
   a changed checksum is rejected. This is an initial loader, not a refresh tool.

4. Apply `V002` once after the first bulk load:

   ```bash
   psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/migrations/V002__complete_history_constraints.sql
   ```

   On an empty application database, both migrations can also run before import,
   but maintaining history indexes and checking foreign keys during every insert
   makes the initial 31.8-million-row load more expensive.

5. Import image references and verify:

   ```bash
   python3 database/import-images.py /path/to/h-and-m-personalized-fashion-recommendations --database "$DATABASE_URL"
   psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/verify-fashion-store.sql
   ```

6. For the mock store, apply V003 and seed the sellable catalog:

   ```bash
   psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/migrations/V003__retain_history_for_removed_products.sql
   psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/seed/mock-catalog.sql
   psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -v expected_products=105100 -f database/verify-fashion-store.sql
   psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f database/verify-mock-catalog.sql
   ```

   This release has 105,100 image-backed products. The seed removes 442 imageless
   catalog entries, preserves 136,646 associated historical purchases, creates
   642,568 variants across 70 size labels, and activates the remaining products.
   All 31,788,324 historical purchases remain. Raw staging data and original
   import-batch counts remain unchanged. Repeating a completed article import
   skips that source and does not restore deliberately removed products.

Migrations are applied manually here; they do not write a Flyway history table.
Do not rerun them against the existing schema. When wiring Flyway into Java,
baseline this existing schema at version 3 after applying the mock-store migration
(or version 2 without it), using a reviewed setup procedure.

The base import starts with products in `DRAFT`. The mock seed adds synthetic
inventory, prices, and activation; these are not source facts or real retail
prices. Article/size hashes determine stock; product-code hashes vary prices.
Each product has at least one stocked variant, with some other sizes sold out.
Mock variants have `MOCK-` SKUs. Repeating the seed preserves existing variants,
prices, and stock, including later stock changes. Accounts and orders remain
empty; no demo credentials are installed.

See `docs/database/README.md` for relationships and application responsibilities.
Production credentials, database dumps, raw datasets, and private customer data
must never be committed here.

## Backend API persistence

Apply any missing migrations in order as the schema owner for the backend's
`postgres` profile. Stop earlier backend versions before starting the upgraded
backend against the shared database. Use a `postgresql://` connection string
for the schema owner in `DATABASE_URL`.

```bash
psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 \
  -f database/migrations/V004__persist_backend_store.sql
psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 \
  -f database/migrations/V005__persist_backend_users.sql
psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 \
  -f database/migrations/V006__persist_backend_sessions_and_events.sql
psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 \
  -f database/migrations/V007__realtime_recommendations.sql
psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 \
  -f database/migrations/V008__confirmed_purchase_recommendations.sql
```

V004–V008 can run independently of the catalog migrations. On startup, the
backend backfills any existing account rows and moves interaction history
from the snapshot to `public.backend_interaction_events` in a transaction.
V007 and V008 can be applied repeatedly. The upgraded backend backfills recommendation records, behavior profiles and confirmed web-store orders from V004 into indexed tables, keeping personal purchase and settled-sale projection changes in the same transaction as checkout, delivery, cancellation and refund. The personal purchase history becomes eligible immediately after checkout confirmation; global sales and co-purchases use paid, delivered orders. Behavior profiles and interaction events are updated in the same lightweight transaction. It preserves H&M imported history. Restart all backend instances using the upgraded code.
Spring Session stores active sessions in `public.backend_http_session` and
`public.backend_http_session_attributes`. See the
[backend PostgreSQL instructions](../backend/README.md#postgresql-profile)
for runtime grants and remote connection settings.

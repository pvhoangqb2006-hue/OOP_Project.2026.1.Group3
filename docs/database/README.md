# Database Documentation

The PostgreSQL schema has three layers. Raw `staging_articles`,
`staging_customers`, and `staging_transactions` retain source fields as text.
The typed catalog and historical tables are loaded from staging. The optional
mock seed creates sellable inventory. Accounts and shopping records start empty
and are populated by Java application workflows.

## Catalog

| Table | Key and relationships | Meaning |
| --- | --- | --- |
| `product_types` | Internal bigint ID, unique integer `source_code` | Dataset product type, name, and group |
| `colours` | Internal bigint ID, unique integer `source_code` | Dataset colour code and name |
| `products` | Internal bigint ID, unique text `article_id`; FKs to type, colour, import batch | One colour-specific H&M article |
| `sizes` | Internal bigint ID, unique size code | Shop-defined size labels |
| `product_variants` | Internal bigint ID, unique SKU and `(product_id, size_id)` | Size-specific selling price, currency, stock, activation |
| `product_images` | Product FK; unique product/path and product/display order | Relative file reference |

`product_code` groups related articles and is deliberately nonunique. Each
article keeps its own name and type; some groups contain inconsistent source
names and classifications. Article and product codes retain leading zeros.
Additional H&M attributes remain available in `staging_articles` and can be
promoted to typed columns/lookups when more filters are implemented.

Image paths are relative to a configurable dataset/media root, for example
`images/010/0108775015.jpg`. Keep image files outside PostgreSQL. The source
contains fewer images than articles. The mock seed removes the 442 catalog items
without images; raw staging articles remain intact.

## Historical data and imports

| Table | Key and relationships | Meaning |
| --- | --- | --- |
| `import_batches` | Internal bigint ID, unique `(source_key, file_checksum)` | Completed source import, count, SHA-256, timestamp |
| `dataset_customers` | Internal bigint ID, unique 64-character source customer ID | Anonymized historical profiles |
| `historical_purchases` | Internal bigint ID, customer/product/batch FKs | One row per source historical purchase |

Historical records refer to products, not size variants: sizes are absent from
the dataset. V003 allows `product_id` to be null only if `source_article_id`
retains the original source identifier. The mock seed uses this to preserve
purchases before deleting imageless catalog entries. For the original source
article ID, query `coalesce(p.article_id, h.source_article_id)` with a left join
to products. Live recommendations must still resolve to existing catalog items.
Rows that repeat are retained. `source_price` is unconstrained
`numeric`, preserving the original decimals, and is not used as a current shop
price. `purchased_on` is `date`; live timestamps are `timestamptz`.
Customer flags remain nullable; an absent flag is not converted to false.
News-frequency spelling is normalized to uppercase, including `None` to `NONE`.
Source customer IDs and postal-code hashes are not store login accounts or
delivery addresses, and the schema does not attempt to identify those people.

The initial loader commits catalog/customers/purchases in one transaction and
locks staging against concurrent writes. Successful source checksums prevent
accidental reimports. Image manifests are imported in a separate transaction;
their checksum identifies paths, not image bytes. A modified source requires a
separately designed refresh migration, rather than overwriting live shop data.

History foreign keys and secondary indexes are installed by V002 after initial
loading. Indexes support customer/date and product/date queries. A BRIN date
index supports date-range scans on the source's broadly chronological history.

## Live store

| Table | Meaning |
| --- | --- |
| `users` | Normalized unique email, password hash, role and status |
| `user_sessions` | Anonymous or user-associated session, expiry |
| `addresses` | Real delivery addresses, at most one default per user |
| `favorites` | Unique user/product pairs |
| `carts` | Exactly one owner: user or session; at most one active cart per owner |
| `cart_items` | Unique cart/variant pairs with positive quantity |
| `orders` | Checkout idempotency key, totals, status, delivery-address snapshot |
| `order_items` | Variant reference plus purchased name, SKU, size, colour and price snapshots |
| `recommendation_requests` | Placement, provider version, context, fallback and latency |
| `recommendation_items` | Ranked products with optional score and reason |
| `interaction_events` | Caller-supplied UUID for idempotency, actor, product, event type and time |

Internal bigint identifiers map to Java `Long`; source identifiers map to
`String`; monetary decimals map to `BigDecimal`. Recommendation components can
continue returning source `article_id` values; the Java adapter resolves those
to `products.id` and checks availability before returning results.

Database checks enforce nonnegative stock/prices, positive quantities, valid
references, allowed status values, cart ownership, and order-total arithmetic.
Updates refresh `updated_at` through database triggers. Ordinarily, referenced
products are archived. The explicit mock cleanup preserves original historical
article IDs and detaches their catalog references before deletion. Live order,
favorite, variant, recommendation, and event references still block deletion.
Only transient cart items and recommendation-result rows use cascading deletes
with their parent.

The mock seed supplies 70 size labels: alpha clothing, children's height sizes,
EU shoes and socks, bra sizes, and one-size items. Prices use VND and are the same
across sizes of an article. Stocks range from 0 to 50, with at least one stocked
variant per product. These are synthetic demo values. `MOCK-` SKUs identify them;
the seed does not reset existing prices or quantities on reruns.

## Java application responsibilities

Database structure does not implement the checkout or authentication services.
The Java application must:

- Hash passwords using an appropriate password-hashing algorithm; never store
  plaintext or use a database session UUID alone as authentication.
- Authorize user/session ownership and validate expiry. Merge anonymous carts
  explicitly at login instead of assigning both owners to a cart.
- Check product and variant activation, requested currency, and size availability.
- Reserve/decrement stock safely in the checkout transaction (row locks or
  conditional stock updates), and use the supplied checkout idempotency key.
- Calculate totals from cart/variant data and order items, enforce a single order
  currency, and reject an empty order. Cross-table totals are application rules.
- Fill and preserve delivery-address and order-item snapshots, enforce status
  transitions, and record purchase events in the same checkout transaction.
- Validate currencies, delivery-address fields, and email format beyond the
  basic database checks. Ensure recommendation ranks/counts match the request.
- Bind the actor from authenticated server context instead of trusting client
  user IDs, and validate attribution of recommendation events.

Executable changes live in `database/migrations/`. Backup and retention policies
should be finalized before deployment; none are installed by these migrations.

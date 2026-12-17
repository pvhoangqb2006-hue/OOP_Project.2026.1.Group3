-- psql script. Supply articles_sha, customers_sha, and transactions_sha (SHA-256).
-- Import the unchanged H&M release whose counts were profiled for this project.
-- A completed checksum is skipped; changing a previously imported source is rejected.
\set ON_ERROR_STOP on
\timing on
BEGIN;
SET LOCAL search_path = public, pg_catalog;
SET LOCAL work_mem = '64MB';
SELECT pg_advisory_xact_lock(20261124, 1);
LOCK TABLE staging_articles, staging_customers, staging_transactions IN SHARE MODE;

CREATE TEMP TABLE expected_sources (source_key text, checksum text, expected_rows bigint) ON COMMIT DROP;
INSERT INTO expected_sources VALUES
    ('articles', :'articles_sha', 105542),
    ('customers', :'customers_sha', 1371980),
    ('transactions', :'transactions_sha', 31788324);

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM expected_sources WHERE checksum !~ '^[0-9a-f]{64}$') THEN
        RAISE EXCEPTION 'Provide valid SHA-256 checksums for all three source files';
    END IF;
    IF EXISTS (SELECT 1 FROM import_batches b JOIN expected_sources e USING (source_key)
               WHERE b.file_checksum <> e.checksum) THEN
        RAISE EXCEPTION 'A source was already imported with a different checksum; use a reviewed refresh procedure';
    END IF;
    IF (SELECT count(*) FROM staging_articles) <> 105542
       OR (SELECT count(*) FROM staging_customers) <> 1371980
       OR (SELECT count(*) FROM staging_transactions) <> 31788324 THEN
        RAISE EXCEPTION 'Staging counts do not match the expected H&M release';
    END IF;
    IF EXISTS (SELECT 1 FROM staging_articles GROUP BY product_type_no
               HAVING count(DISTINCT product_type_name) > 1 OR count(DISTINCT product_group_name) > 1)
       OR EXISTS (SELECT 1 FROM staging_articles GROUP BY colour_group_code
                  HAVING count(DISTINCT colour_group_name) > 1) THEN
        RAISE EXCEPTION 'Source lookup codes have inconsistent labels';
    END IF;
    IF EXISTS (SELECT 1 FROM staging_customers
               WHERE nullif("FN", '') NOT IN ('0', '1', '0.0', '1.0')
                  OR nullif("Active", '') NOT IN ('0', '1', '0.0', '1.0')) THEN
        RAISE EXCEPTION 'Unexpected customer flag value';
    END IF;
END;
$$;

SELECT EXISTS (SELECT 1 FROM import_batches WHERE source_key = 'articles') AS loaded \gset articles_
\if :articles_loaded
\echo Articles already imported; skipping.
\else
INSERT INTO import_batches (source_key, source_filename, file_checksum, row_count)
VALUES ('articles', 'articles.csv', :'articles_sha', 105542);

INSERT INTO product_types (source_code, name, group_name)
SELECT DISTINCT product_type_no::integer, product_type_name, product_group_name
FROM staging_articles ORDER BY 1;

INSERT INTO colours (source_code, name)
SELECT DISTINCT colour_group_code::integer, colour_group_name FROM staging_articles ORDER BY 1;

INSERT INTO products (article_id, product_code, name, description, product_type_id, colour_id, import_batch_id)
SELECT a.article_id, a.product_code, a.prod_name, nullif(a.detail_desc, ''), t.id, c.id, b.id
FROM staging_articles a
JOIN product_types t ON t.source_code = a.product_type_no::integer
JOIN colours c ON c.source_code = a.colour_group_code::integer
CROSS JOIN import_batches b
WHERE b.source_key = 'articles'
ORDER BY a.article_id;

DO $$
BEGIN
    IF (SELECT count(*) FROM products p JOIN import_batches b ON b.id=p.import_batch_id WHERE b.source_key='articles') <> 105542 THEN
        RAISE EXCEPTION 'Initial catalog import count differs from the source';
    END IF;
END;
$$;
\endif

SELECT EXISTS (SELECT 1 FROM import_batches WHERE source_key = 'customers') AS loaded \gset customers_
\if :customers_loaded
\echo Dataset customers already imported; skipping.
\else
INSERT INTO import_batches (source_key, source_filename, file_checksum, row_count)
VALUES ('customers', 'customers.csv', :'customers_sha', 1371980);

INSERT INTO dataset_customers (
    source_customer_id, age, club_member_status, fashion_news_frequency, fn, active, postal_code_hash, import_batch_id
)
SELECT c.customer_id, nullif(c.age, '')::smallint, nullif(c.club_member_status, ''),
       upper(nullif(c.fashion_news_frequency, '')),
       CASE WHEN nullif(c."FN", '') IS NULL THEN NULL ELSE c."FN"::numeric::integer::boolean END,
       CASE WHEN nullif(c."Active", '') IS NULL THEN NULL ELSE c."Active"::numeric::integer::boolean END,
       nullif(c.postal_code, ''), b.id
FROM staging_customers c CROSS JOIN import_batches b
WHERE b.source_key = 'customers'
ORDER BY c.customer_id;
\endif

SELECT EXISTS (SELECT 1 FROM import_batches WHERE source_key = 'transactions') AS loaded \gset transactions_
\if :transactions_loaded
\echo Historical purchases already imported; skipping.
\else
INSERT INTO import_batches (source_key, source_filename, file_checksum, row_count)
VALUES ('transactions', 'transactions_train.csv', :'transactions_sha', 31788324);

-- Row-for-row insert: repeated source purchases are intentional and are not deduplicated.
INSERT INTO historical_purchases (dataset_customer_id, product_id, purchased_on, source_price, sales_channel_id, import_batch_id)
SELECT c.id, p.id, t.t_dat::date, t.price::numeric, t.sales_channel_id::smallint, b.id
FROM staging_transactions t
JOIN dataset_customers c ON c.source_customer_id = t.customer_id
JOIN products p ON p.article_id = t.article_id
CROSS JOIN import_batches b
WHERE b.source_key = 'transactions';
\endif

DO $$
BEGIN
    -- Existing catalog rows may have been deliberately removed by mock-catalog.sql.
    -- Completed article batches are skipped without restoring those products.
    IF (SELECT count(*) FROM dataset_customers c JOIN import_batches b ON b.id=c.import_batch_id WHERE b.source_key='customers') <> 1371980
       OR (SELECT count(*) FROM historical_purchases h JOIN import_batches b ON b.id=h.import_batch_id WHERE b.source_key='transactions') <> 31788324 THEN
        RAISE EXCEPTION 'Imported counts differ from source counts, possibly due to missing references';
    END IF;
    RAISE NOTICE 'Verified import tracking and complete customer/purchase counts.';
END;
$$;
COMMIT;

ANALYZE products;
ANALYZE dataset_customers;
ANALYZE historical_purchases;

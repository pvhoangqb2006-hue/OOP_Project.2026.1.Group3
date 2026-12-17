-- Run with psql from the dataset directory so the relative CSV paths resolve:
-- psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f /path/to/project/database/import-staging-data.sql
-- Imports the complete H&M customers and historical purchases files.
-- Raw columns stay text; identifiers, blanks, and original price precision are preserved.
-- Existing tables deliberately cause an error instead of appending duplicates.
-- All changes roll back on failure. Products, users, and staging_articles are untouched.
\set ON_ERROR_STOP on
\timing on

BEGIN;

CREATE TABLE public.staging_customers (
    customer_id             text,
    "FN"                    text,
    "Active"                text,
    club_member_status      text,
    fashion_news_frequency  text,
    age                     text,
    postal_code             text
);

CREATE TABLE public.staging_transactions (
    t_dat             text,
    customer_id       text,
    article_id        text,
    price             text,
    sales_channel_id  text
);

COMMENT ON TABLE public.staging_customers IS
    'Raw H&M customers.csv; anonymized dataset profiles, not store login accounts.';
COMMENT ON TABLE public.staging_transactions IS
    'Raw H&M transactions_train.csv; historical purchase rows, not live store orders. Repeated rows are preserved.';

\echo Loading customers.csv...
\copy public.staging_customers FROM 'customers.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8')

\echo Loading transactions_train.csv...
\copy public.staging_transactions FROM 'transactions_train.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8')

-- Expected counts for this dataset release; abort rather than commit a partial file.
DO $$
DECLARE
    customer_rows bigint;
    transaction_rows bigint;
BEGIN
    SELECT count(*) INTO customer_rows FROM public.staging_customers;
    SELECT count(*) INTO transaction_rows FROM public.staging_transactions;
    IF customer_rows <> 1371980 OR transaction_rows <> 31788324 THEN
        RAISE EXCEPTION 'Unexpected counts: customers=%, transactions=%',
            customer_rows, transaction_rows;
    END IF;
    RAISE NOTICE 'Verified % customers and % historical purchase rows.',
        customer_rows, transaction_rows;
END;
$$;

COMMIT;

ANALYZE public.staging_customers;
ANALYZE public.staging_transactions;

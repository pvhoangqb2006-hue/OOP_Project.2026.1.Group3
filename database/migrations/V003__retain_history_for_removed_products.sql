-- Keep source article identifiers when a mock catalog item is deliberately removed.
-- This does not delete products or purchases by itself.
BEGIN;
SET LOCAL search_path = public, pg_catalog;

ALTER TABLE historical_purchases
    ADD COLUMN source_article_id varchar(10),
    ALTER COLUMN product_id DROP NOT NULL,
    ADD CONSTRAINT history_source_article_format CHECK (source_article_id ~ '^[0-9]{10}$') NOT VALID,
    ADD CONSTRAINT history_requires_article CHECK (product_id IS NOT NULL OR source_article_id IS NOT NULL) NOT VALID;

ALTER TABLE historical_purchases
    VALIDATE CONSTRAINT history_source_article_format,
    VALIDATE CONSTRAINT history_requires_article;

COMMENT ON COLUMN historical_purchases.source_article_id IS
    'Original article ID retained before a catalog product is removed; otherwise resolve it via product_id.';
COMMENT ON COLUMN historical_purchases.product_id IS
    'Nullable only when the original article ID is retained in source_article_id. The FK still prevents accidental product deletion.';
COMMIT;

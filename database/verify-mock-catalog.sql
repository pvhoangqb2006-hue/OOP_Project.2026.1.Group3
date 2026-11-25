-- Read-only checks for this dataset's initial mock store.
\set ON_ERROR_STOP on
BEGIN READ ONLY;
SET LOCAL search_path = public, pg_catalog;
DO $$
BEGIN
    IF (SELECT count(*) FROM products) <> 105100
       OR (SELECT count(*) FROM historical_purchases) <> 31788324 THEN
        RAISE EXCEPTION 'Mock catalog or historical purchase count differs from expectations';
    END IF;
    IF EXISTS (SELECT 1 FROM products p WHERE p.status <> 'ACTIVE'
        OR NOT EXISTS (SELECT 1 FROM product_images i WHERE i.product_id=p.id)
        OR NOT EXISTS (SELECT 1 FROM product_variants v WHERE v.product_id=p.id AND v.is_active AND v.stock_quantity>0)) THEN
        RAISE EXCEPTION 'A product is inactive, imageless, or has no stocked active variant';
    END IF;
    IF EXISTS (SELECT 1 FROM product_variants WHERE currency_code <> 'VND' OR selling_price<=0
        OR stock_quantity NOT BETWEEN 0 AND 50 OR NOT is_active OR sku NOT LIKE 'MOCK-%') THEN
        RAISE EXCEPTION 'Variant mock price, stock, SKU, or activation is invalid';
    END IF;
    IF EXISTS (SELECT product_id FROM product_variants GROUP BY product_id
               HAVING count(DISTINCT selling_price)>1 OR count(DISTINCT currency_code)>1) THEN
        RAISE EXCEPTION 'Sizes of the same mock product have inconsistent pricing';
    END IF;
    -- Reconcile all detached historical purchases to the original source rows.
    IF EXISTS (
        WITH expected AS (
            SELECT t.article_id,count(*) AS n FROM staging_transactions t
            LEFT JOIN products p ON p.article_id=t.article_id
            WHERE p.id IS NULL GROUP BY t.article_id
        ), actual AS (
            SELECT source_article_id AS article_id,count(*) AS n FROM historical_purchases
            WHERE product_id IS NULL GROUP BY source_article_id
        )
        SELECT 1 FROM expected e FULL JOIN actual a USING(article_id)
        WHERE e.n IS DISTINCT FROM a.n
    ) THEN
        RAISE EXCEPTION 'Preserved historical purchases do not match removed source articles';
    END IF;
    RAISE NOTICE 'PASS: mock catalog coverage, prices, stock, activation, and preserved purchase history.';
END;
$$;
ROLLBACK;

-- Synthetic demo inventory only; none of these sizes, prices, or stocks are source facts.
-- Apply V003 first. Run with psql -X -v ON_ERROR_STOP=1 -f database/seed/mock-catalog.sql
-- Reruns preserve existing variants, prices, stock, and archived products.
\set ON_ERROR_STOP on
\timing on
BEGIN;
SET LOCAL search_path = public, pg_catalog;
SELECT pg_advisory_xact_lock(20261124, 1);
LOCK TABLE products, product_variants, sizes IN SHARE ROW EXCLUSIVE MODE;
LOCK TABLE product_images, staging_articles IN SHARE MODE;

CREATE TEMP TABLE before_mock ON COMMIT DROP AS
SELECT (SELECT count(*) FROM products) AS products,
       (SELECT count(*) FROM historical_purchases) AS purchases;

CREATE TEMP TABLE removed_catalog ON COMMIT DROP AS
SELECT p.id, p.article_id FROM products p
WHERE NOT EXISTS (SELECT 1 FROM product_images i WHERE i.product_id=p.id);
ALTER TABLE removed_catalog ADD PRIMARY KEY (id);

-- Preserve all historical purchases rather than cascading their deletion.
UPDATE historical_purchases h
SET source_article_id=r.article_id, product_id=NULL
FROM removed_catalog r WHERE h.product_id=r.id;

-- Any live favorite, variant, recommendation, or event reference blocks this
-- deletion through its existing FK and rolls back the entire seed transaction.
DELETE FROM products p USING removed_catalog r WHERE p.id=r.id;

CREATE TEMP TABLE mock_product_plan ON COMMIT DROP AS
SELECT p.id AS product_id, p.article_id,
    CASE
        WHEN t.group_name='Shoes' AND a.index_name='Baby Sizes 50-98'
            THEN ARRAY['SHOE_EU_18','SHOE_EU_19','SHOE_EU_20','SHOE_EU_21','SHOE_EU_22','SHOE_EU_23','SHOE_EU_24']
        WHEN t.group_name='Shoes' AND a.index_name='Children Sizes 134-170'
            THEN ARRAY['SHOE_EU_34','SHOE_EU_35','SHOE_EU_36','SHOE_EU_37','SHOE_EU_38','SHOE_EU_39','SHOE_EU_40']
        WHEN t.group_name='Shoes' AND a.index_group_name='Baby/Children'
            THEN ARRAY['SHOE_EU_25','SHOE_EU_26','SHOE_EU_27','SHOE_EU_28','SHOE_EU_29','SHOE_EU_30','SHOE_EU_31','SHOE_EU_32','SHOE_EU_33','SHOE_EU_34']
        WHEN t.group_name='Shoes' AND a.index_group_name='Menswear'
            THEN ARRAY['SHOE_EU_40','SHOE_EU_41','SHOE_EU_42','SHOE_EU_43','SHOE_EU_44','SHOE_EU_45']
        WHEN t.group_name='Shoes'
            THEN ARRAY['SHOE_EU_36','SHOE_EU_37','SHOE_EU_38','SHOE_EU_39','SHOE_EU_40','SHOE_EU_41']
        WHEN t.group_name='Socks & Tights' AND a.index_group_name='Baby/Children'
            THEN ARRAY['SOCK_EU_22_24','SOCK_EU_25_27','SOCK_EU_28_30','SOCK_EU_31_33','SOCK_EU_34_36']
        WHEN t.group_name='Socks & Tights'
            THEN ARRAY['SOCK_EU_35_38','SOCK_EU_39_42','SOCK_EU_43_46']
        WHEN t.group_name IN ('Garment Upper body','Garment Lower body','Garment Full body','Underwear','Nightwear','Underwear/nightwear','Swimwear')
             AND a.index_name='Baby Sizes 50-98'
            THEN ARRAY['HEIGHT_56','HEIGHT_62','HEIGHT_68','HEIGHT_74','HEIGHT_80','HEIGHT_86','HEIGHT_92','HEIGHT_98']
        WHEN t.group_name IN ('Garment Upper body','Garment Lower body','Garment Full body','Underwear','Nightwear','Underwear/nightwear','Swimwear')
             AND a.index_name='Children Sizes 134-170'
            THEN ARRAY['HEIGHT_134','HEIGHT_140','HEIGHT_146','HEIGHT_152','HEIGHT_158','HEIGHT_164','HEIGHT_170']
        WHEN t.group_name IN ('Garment Upper body','Garment Lower body','Garment Full body','Underwear','Nightwear','Underwear/nightwear','Swimwear')
             AND a.index_group_name='Baby/Children'
            THEN ARRAY['HEIGHT_92','HEIGHT_98','HEIGHT_104','HEIGHT_110','HEIGHT_116','HEIGHT_122','HEIGHT_128','HEIGHT_134','HEIGHT_140']
        WHEN t.name='Bra'
            THEN ARRAY['BRA_70A','BRA_70B','BRA_75A','BRA_75B','BRA_75C','BRA_80B','BRA_80C','BRA_85B']
        WHEN t.group_name IN ('Garment Upper body','Garment Lower body','Garment Full body','Underwear','Nightwear','Underwear/nightwear','Swimwear')
            THEN ARRAY['APP_XS','APP_S','APP_M','APP_L','APP_XL','APP_XXL']
        WHEN t.name IN ('Belt','Gloves') THEN ARRAY['APP_S','APP_M','APP_L']
        ELSE ARRAY['ONE_SIZE']
    END AS size_codes,
    (
        CASE
            WHEN t.name IN ('Coat','Jacket','Blazer','Outdoor overall') THEN 699000
            WHEN t.group_name='Shoes' THEN 499000
            WHEN t.group_name='Garment Full body' THEN 449000
            WHEN t.name IN ('Sweater','Hoodie','Cardigan') THEN 349000
            WHEN t.group_name='Garment Lower body' THEN 299000
            WHEN t.group_name IN ('Nightwear','Underwear/nightwear') THEN 249000
            WHEN t.group_name='Swimwear' THEN 249000
            WHEN t.group_name='Bags' OR t.name='Bag' THEN 299000
            WHEN t.group_name='Underwear' THEN 149000
            WHEN t.group_name='Socks & Tights' THEN 59000
            WHEN t.group_name='Garment Upper body' THEN 179000
            WHEN t.group_name='Furniture' THEN 699000
            ELSE 99000
        END + 10000 * (('x'||substr(md5('mock-price-v1:'||p.product_code),1,8))::bit(32)::bigint % 16)
    )::numeric(14,2) AS selling_price
FROM products p
JOIN product_types t ON t.id=p.product_type_id
JOIN staging_articles a ON a.article_id=p.article_id;

DO $$
BEGIN
    IF (SELECT count(*) FROM mock_product_plan) <> (SELECT count(*) FROM products) THEN
        RAISE EXCEPTION 'Missing or duplicate source classifications; mock plan does not cover the catalog exactly';
    END IF;
END;
$$;

INSERT INTO sizes(code,label)
SELECT DISTINCT s.code,
    CASE
        WHEN s.code='ONE_SIZE' THEN 'One size'
        WHEN s.code LIKE 'APP_%' THEN substr(s.code,5)
        WHEN s.code LIKE 'HEIGHT_%' THEN substr(s.code,8)||' cm'
        WHEN s.code LIKE 'SHOE_EU_%' THEN 'EU '||substr(s.code,9)
        WHEN s.code LIKE 'SOCK_EU_%' THEN 'EU '||replace(substr(s.code,9),'_','-')
        WHEN s.code LIKE 'BRA_%' THEN substr(s.code,5)
    END
FROM mock_product_plan p CROSS JOIN LATERAL unnest(p.size_codes) AS s(code)
ON CONFLICT (code) DO NOTHING;

INSERT INTO product_variants(product_id,size_id,sku,selling_price,currency_code,stock_quantity,is_active)
SELECT p.product_id,sz.id,'MOCK-'||p.article_id||'-'||s.code,p.selling_price,'VND',
    CASE WHEN s.position=1 THEN 10+(h.value%41)::integer
         WHEN h.value%10=0 THEN 0
         ELSE 5+(h.value%46)::integer END,
    true
FROM mock_product_plan p
CROSS JOIN LATERAL unnest(p.size_codes) WITH ORDINALITY AS s(code,position)
JOIN sizes sz ON sz.code=s.code
CROSS JOIN LATERAL (
    SELECT ('x'||substr(md5('mock-stock-v1:'||p.article_id||':'||s.code),1,8))::bit(32)::bigint AS value
) h
ON CONFLICT (product_id,size_id) DO NOTHING;

UPDATE products p SET status='ACTIVE'
WHERE p.status='DRAFT' AND EXISTS (
    SELECT 1 FROM product_variants v WHERE v.product_id=p.id AND v.is_active AND v.stock_quantity>0
);

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM products p WHERE NOT EXISTS (SELECT 1 FROM product_images i WHERE i.product_id=p.id)) THEN
        RAISE EXCEPTION 'Products without images remain';
    END IF;
    IF EXISTS (SELECT 1 FROM products p WHERE p.status='ACTIVE' AND NOT EXISTS (
        SELECT 1 FROM product_variants v WHERE v.product_id=p.id AND v.is_active AND v.stock_quantity>0 AND v.selling_price>0
    )) THEN
        RAISE EXCEPTION 'Active product has no stocked, priced variant';
    END IF;
    IF (SELECT count(*) FROM products) <> (SELECT products FROM before_mock)-(SELECT count(*) FROM removed_catalog)
       OR (SELECT count(*) FROM historical_purchases) <> (SELECT purchases FROM before_mock) THEN
        RAISE EXCEPTION 'Catalog removal counts differ, or historical purchases were lost';
    END IF;
END;
$$;

SELECT (SELECT count(*) FROM removed_catalog) AS removed_products,
       (SELECT count(*) FROM products WHERE status='ACTIVE') AS active_products,
       (SELECT count(*) FROM product_variants) AS total_variants;
COMMIT;
ANALYZE products;
ANALYZE product_variants;
ANALYZE sizes;
ANALYZE historical_purchases;

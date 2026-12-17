\set ON_ERROR_STOP on
\pset pager off
\pset format unaligned
\pset tuples_only on
\o '/home/baolg/Projects/OOP_Project.2026.1.Group3/database/test-results/queries-500-progress.log'

BEGIN;
SET LOCAL search_path=public,pg_catalog;
SET LOCAL lock_timeout='5s';
SET LOCAL statement_timeout='60s';
CREATE TEMP TABLE sample_products ON COMMIT DROP AS
 SELECT row_number() OVER(ORDER BY id) AS n,* FROM(SELECT * FROM products ORDER BY id LIMIT 100) p;
CREATE TEMP TABLE sample_customers ON COMMIT DROP AS
 SELECT row_number() OVER(ORDER BY id) AS n,id FROM(SELECT DISTINCT dataset_customer_id AS id FROM(SELECT dataset_customer_id FROM historical_purchases ORDER BY id LIMIT 20000) h ORDER BY 1 LIMIT 40) q;
CREATE TEMP TABLE sample_history_products ON COMMIT DROP AS
 SELECT row_number() OVER(ORDER BY id) AS n,id FROM(SELECT DISTINCT product_id AS id FROM(SELECT product_id FROM historical_purchases ORDER BY id LIMIT 20000) h WHERE product_id IS NOT NULL ORDER BY 1 LIMIT 40) q;
CREATE TEMP TABLE sample_removed ON COMMIT DROP AS
 SELECT row_number() OVER(ORDER BY article_id) AS n,article_id FROM(SELECT DISTINCT source_article_id AS article_id FROM historical_purchases WHERE product_id IS NULL ORDER BY 1 LIMIT 20) q;
DO $$ BEGIN
 IF (SELECT count(*) FROM sample_customers)<>40 OR (SELECT count(*) FROM sample_history_products)<>40 OR (SELECT count(*) FROM sample_removed)<>20 THEN
  RAISE EXCEPTION 'Insufficient sample data';
 END IF;
 IF EXISTS(SELECT 1 FROM users WHERE id BETWEEN -9250999 AND -9250000)
 OR EXISTS(SELECT 1 FROM product_variants WHERE id BETWEEN -9250999 AND -9250000)
 OR EXISTS(SELECT 1 FROM sizes WHERE code LIKE '__TEST500%') THEN
  RAISE EXCEPTION 'Fixture ID/code collision; stopping without changes';
 END IF;
END $$;
CREATE TEMP TABLE test_results(test_id integer PRIMARY KEY,category text,name text,expected_sqlstate text,actual_sqlstate text,passed boolean,elapsed_ms numeric,error_message text) ON COMMIT DROP;
CREATE FUNCTION pg_temp.run_case(test_id integer,category text,name text,statement text,expected_state text)
RETURNS void LANGUAGE plpgsql AS $$
DECLARE started timestamptz:=clock_timestamp(); actual_state text:='00000'; message text:=''; ok boolean:=false; answer boolean;
BEGIN
 BEGIN
  EXECUTE statement INTO answer;
  ok := expected_state='00000' AND answer IS TRUE;
  IF NOT ok THEN message := CASE WHEN expected_state<>'00000' THEN 'Expected constraint rejection did not occur' ELSE 'Assertion returned false, NULL, or no rows' END; END IF;
 EXCEPTION WHEN OTHERS THEN
  GET STACKED DIAGNOSTICS actual_state=RETURNED_SQLSTATE,message=MESSAGE_TEXT;
  ok := actual_state=expected_state AND expected_state<>'00000';
 END;
 INSERT INTO test_results VALUES(test_id,category,name,expected_state,actual_state,ok,round((extract(epoch FROM clock_timestamp()-started)*1000)::numeric,3),message);
END $$;

-- 001: schema_integrity / Table exists: addresses
SELECT pg_temp.run_case(1,'schema_integrity','Table exists: addresses','SELECT to_regclass(''public.addresses'') IS NOT NULL','00000');
-- 002: schema_integrity / Table exists: cart_items
SELECT pg_temp.run_case(2,'schema_integrity','Table exists: cart_items','SELECT to_regclass(''public.cart_items'') IS NOT NULL','00000');
-- 003: schema_integrity / Table exists: carts
SELECT pg_temp.run_case(3,'schema_integrity','Table exists: carts','SELECT to_regclass(''public.carts'') IS NOT NULL','00000');
-- 004: schema_integrity / Table exists: colours
SELECT pg_temp.run_case(4,'schema_integrity','Table exists: colours','SELECT to_regclass(''public.colours'') IS NOT NULL','00000');
-- 005: schema_integrity / Table exists: dataset_customers
SELECT pg_temp.run_case(5,'schema_integrity','Table exists: dataset_customers','SELECT to_regclass(''public.dataset_customers'') IS NOT NULL','00000');
-- 006: schema_integrity / Table exists: favorites
SELECT pg_temp.run_case(6,'schema_integrity','Table exists: favorites','SELECT to_regclass(''public.favorites'') IS NOT NULL','00000');
-- 007: schema_integrity / Table exists: historical_purchases
SELECT pg_temp.run_case(7,'schema_integrity','Table exists: historical_purchases','SELECT to_regclass(''public.historical_purchases'') IS NOT NULL','00000');
-- 008: schema_integrity / Table exists: import_batches
SELECT pg_temp.run_case(8,'schema_integrity','Table exists: import_batches','SELECT to_regclass(''public.import_batches'') IS NOT NULL','00000');
-- 009: schema_integrity / Table exists: interaction_events
SELECT pg_temp.run_case(9,'schema_integrity','Table exists: interaction_events','SELECT to_regclass(''public.interaction_events'') IS NOT NULL','00000');
-- 010: schema_integrity / Table exists: order_items
SELECT pg_temp.run_case(10,'schema_integrity','Table exists: order_items','SELECT to_regclass(''public.order_items'') IS NOT NULL','00000');
-- 011: schema_integrity / Table exists: orders
SELECT pg_temp.run_case(11,'schema_integrity','Table exists: orders','SELECT to_regclass(''public.orders'') IS NOT NULL','00000');
-- 012: schema_integrity / Table exists: product_images
SELECT pg_temp.run_case(12,'schema_integrity','Table exists: product_images','SELECT to_regclass(''public.product_images'') IS NOT NULL','00000');
-- 013: schema_integrity / Table exists: product_types
SELECT pg_temp.run_case(13,'schema_integrity','Table exists: product_types','SELECT to_regclass(''public.product_types'') IS NOT NULL','00000');
-- 014: schema_integrity / Table exists: product_variants
SELECT pg_temp.run_case(14,'schema_integrity','Table exists: product_variants','SELECT to_regclass(''public.product_variants'') IS NOT NULL','00000');
-- 015: schema_integrity / Table exists: products
SELECT pg_temp.run_case(15,'schema_integrity','Table exists: products','SELECT to_regclass(''public.products'') IS NOT NULL','00000');
-- 016: schema_integrity / Table exists: recommendation_items
SELECT pg_temp.run_case(16,'schema_integrity','Table exists: recommendation_items','SELECT to_regclass(''public.recommendation_items'') IS NOT NULL','00000');
-- 017: schema_integrity / Table exists: recommendation_requests
SELECT pg_temp.run_case(17,'schema_integrity','Table exists: recommendation_requests','SELECT to_regclass(''public.recommendation_requests'') IS NOT NULL','00000');
-- 018: schema_integrity / Table exists: sizes
SELECT pg_temp.run_case(18,'schema_integrity','Table exists: sizes','SELECT to_regclass(''public.sizes'') IS NOT NULL','00000');
-- 019: schema_integrity / Table exists: staging_articles
SELECT pg_temp.run_case(19,'schema_integrity','Table exists: staging_articles','SELECT to_regclass(''public.staging_articles'') IS NOT NULL','00000');
-- 020: schema_integrity / Table exists: staging_customers
SELECT pg_temp.run_case(20,'schema_integrity','Table exists: staging_customers','SELECT to_regclass(''public.staging_customers'') IS NOT NULL','00000');
-- 021: schema_integrity / Table exists: staging_transactions
SELECT pg_temp.run_case(21,'schema_integrity','Table exists: staging_transactions','SELECT to_regclass(''public.staging_transactions'') IS NOT NULL','00000');
-- 022: schema_integrity / Table exists: user_sessions
SELECT pg_temp.run_case(22,'schema_integrity','Table exists: user_sessions','SELECT to_regclass(''public.user_sessions'') IS NOT NULL','00000');
-- 023: schema_integrity / Table exists: users
SELECT pg_temp.run_case(23,'schema_integrity','Table exists: users','SELECT to_regclass(''public.users'') IS NOT NULL','00000');
-- 024: schema_integrity / Product count
SELECT pg_temp.run_case(24,'schema_integrity','Product count','SELECT (SELECT count(*) FROM products)=105100','00000');
-- 025: schema_integrity / Historical customer count
SELECT pg_temp.run_case(25,'schema_integrity','Historical customer count','SELECT (SELECT count(*) FROM dataset_customers)=1371980','00000');
-- 026: schema_integrity / Historical purchase count
SELECT pg_temp.run_case(26,'schema_integrity','Historical purchase count','SELECT (SELECT count(*) FROM historical_purchases)=31788324','00000');
-- 027: schema_integrity / Variant count
SELECT pg_temp.run_case(27,'schema_integrity','Variant count','SELECT (SELECT count(*) FROM product_variants)=642568','00000');
-- 028: schema_integrity / Size count
SELECT pg_temp.run_case(28,'schema_integrity','Size count','SELECT (SELECT count(*) FROM sizes)=70','00000');
-- 029: schema_integrity / Image count
SELECT pg_temp.run_case(29,'schema_integrity','Image count','SELECT (SELECT count(*) FROM product_images)=105100','00000');
-- 030: schema_integrity / Every product has an image
SELECT pg_temp.run_case(30,'schema_integrity','Every product has an image','SELECT NOT EXISTS(SELECT 1 FROM products p WHERE NOT EXISTS(SELECT 1 FROM product_images i WHERE i.product_id=p.id))','00000');
-- 031: schema_integrity / All catalog products active
SELECT pg_temp.run_case(31,'schema_integrity','All catalog products active','SELECT NOT EXISTS(SELECT 1 FROM products WHERE status<>''ACTIVE'')','00000');
-- 032: schema_integrity / Every product has available stock
SELECT pg_temp.run_case(32,'schema_integrity','Every product has available stock','SELECT NOT EXISTS(SELECT 1 FROM products p WHERE NOT EXISTS(SELECT 1 FROM product_variants v WHERE v.product_id=p.id AND v.is_active AND v.stock_quantity>0))','00000');
-- 033: schema_integrity / Variant stock and activation
SELECT pg_temp.run_case(33,'schema_integrity','Variant stock and activation','SELECT NOT EXISTS(SELECT 1 FROM product_variants WHERE stock_quantity NOT BETWEEN 0 AND 50 OR NOT is_active)','00000');
-- 034: schema_integrity / Mock VND price bounds
SELECT pg_temp.run_case(34,'schema_integrity','Mock VND price bounds','SELECT NOT EXISTS(SELECT 1 FROM product_variants WHERE selling_price NOT BETWEEN 59000 AND 849000 OR currency_code<>''VND'')','00000');
-- 035: schema_integrity / Consistent price across sizes
SELECT pg_temp.run_case(35,'schema_integrity','Consistent price across sizes','SELECT NOT EXISTS(SELECT product_id FROM product_variants GROUP BY product_id HAVING count(DISTINCT selling_price)>1)','00000');
-- 036: schema_integrity / Source article IDs preserve zeros
SELECT pg_temp.run_case(36,'schema_integrity','Source article IDs preserve zeros','SELECT NOT EXISTS(SELECT 1 FROM products WHERE article_id !~ ''^0[0-9]{9}$'')','00000');
-- 037: schema_integrity / Detached history retained
SELECT pg_temp.run_case(37,'schema_integrity','Detached history retained','SELECT (SELECT count(*) FROM historical_purchases WHERE product_id IS NULL AND source_article_id IS NOT NULL)=136646','00000');
-- 038: schema_integrity / Historical article reference present
SELECT pg_temp.run_case(38,'schema_integrity','Historical article reference present','SELECT NOT EXISTS(SELECT 1 FROM historical_purchases WHERE product_id IS NULL AND source_article_id IS NULL)','00000');
-- 039: schema_integrity / Historical prices finite and nonnegative
SELECT pg_temp.run_case(39,'schema_integrity','Historical prices finite and nonnegative','SELECT NOT EXISTS(SELECT 1 FROM historical_purchases WHERE source_price<0 OR source_price IN (''NaN''::numeric,''Infinity''::numeric))','00000');
-- 040: schema_integrity / Historical date bounds
SELECT pg_temp.run_case(40,'schema_integrity','Historical date bounds','SELECT (SELECT min(purchased_on)=DATE ''2018-09-20'' AND max(purchased_on)=DATE ''2020-09-22'' FROM historical_purchases)','00000');
-- 041: schema_integrity / Raw article count preserved
SELECT pg_temp.run_case(41,'schema_integrity','Raw article count preserved','SELECT (SELECT count(*) FROM staging_articles)=105542','00000');
-- 042: schema_integrity / Raw customer count preserved
SELECT pg_temp.run_case(42,'schema_integrity','Raw customer count preserved','SELECT (SELECT count(*) FROM staging_customers)=1371980','00000');
-- 043: schema_integrity / Raw purchase count preserved
SELECT pg_temp.run_case(43,'schema_integrity','Raw purchase count preserved','SELECT (SELECT count(*) FROM staging_transactions)=31788324','00000');
-- 044: schema_integrity / Four completed source imports
SELECT pg_temp.run_case(44,'schema_integrity','Four completed source imports','SELECT (SELECT count(*) FROM import_batches)=4','00000');
-- 045: schema_integrity / All constraints validated
SELECT pg_temp.run_case(45,'schema_integrity','All constraints validated','SELECT NOT EXISTS(SELECT 1 FROM pg_constraint WHERE connamespace=''public''::regnamespace AND NOT convalidated)','00000');
-- 046: schema_integrity / All indexes valid
SELECT pg_temp.run_case(46,'schema_integrity','All indexes valid','SELECT NOT EXISTS(SELECT 1 FROM pg_index i JOIN pg_class t ON t.oid=i.indrelid WHERE t.relnamespace=''public''::regnamespace AND NOT i.indisvalid)','00000');
-- 047: schema_integrity / Application tables have primary keys
SELECT pg_temp.run_case(47,'schema_integrity','Application tables have primary keys','SELECT NOT EXISTS(SELECT 1 FROM pg_class t WHERE t.relnamespace=''public''::regnamespace AND t.relkind=''r'' AND t.relname NOT LIKE ''staging_%'' AND NOT EXISTS(SELECT 1 FROM pg_constraint c WHERE c.conrelid=t.oid AND c.contype=''p''))','00000');
-- 048: schema_integrity / Historical foreign keys installed
SELECT pg_temp.run_case(48,'schema_integrity','Historical foreign keys installed','SELECT (SELECT count(*) FROM pg_constraint WHERE conrelid=''historical_purchases''::regclass AND contype=''f'')=3','00000');
-- 049: schema_integrity / Product type lookup count
SELECT pg_temp.run_case(49,'schema_integrity','Product type lookup count','SELECT (SELECT count(*) FROM product_types)=132','00000');
-- 050: schema_integrity / Colour lookup count
SELECT pg_temp.run_case(50,'schema_integrity','Colour lookup count','SELECT (SELECT count(*) FROM colours)=50','00000');
\echo Completed 50 of 500 checks
-- 051: catalog / Article lookup 1
SELECT pg_temp.run_case(51,'catalog','Article lookup 1','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=1','00000');
-- 052: catalog / Article lookup 2
SELECT pg_temp.run_case(52,'catalog','Article lookup 2','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=2','00000');
-- 053: catalog / Article lookup 3
SELECT pg_temp.run_case(53,'catalog','Article lookup 3','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=3','00000');
-- 054: catalog / Article lookup 4
SELECT pg_temp.run_case(54,'catalog','Article lookup 4','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=4','00000');
-- 055: catalog / Article lookup 5
SELECT pg_temp.run_case(55,'catalog','Article lookup 5','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=5','00000');
-- 056: catalog / Article lookup 6
SELECT pg_temp.run_case(56,'catalog','Article lookup 6','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=6','00000');
-- 057: catalog / Article lookup 7
SELECT pg_temp.run_case(57,'catalog','Article lookup 7','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=7','00000');
-- 058: catalog / Article lookup 8
SELECT pg_temp.run_case(58,'catalog','Article lookup 8','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=8','00000');
-- 059: catalog / Article lookup 9
SELECT pg_temp.run_case(59,'catalog','Article lookup 9','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=9','00000');
-- 060: catalog / Article lookup 10
SELECT pg_temp.run_case(60,'catalog','Article lookup 10','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=10','00000');
-- 061: catalog / Article lookup 11
SELECT pg_temp.run_case(61,'catalog','Article lookup 11','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=11','00000');
-- 062: catalog / Article lookup 12
SELECT pg_temp.run_case(62,'catalog','Article lookup 12','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=12','00000');
-- 063: catalog / Article lookup 13
SELECT pg_temp.run_case(63,'catalog','Article lookup 13','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=13','00000');
-- 064: catalog / Article lookup 14
SELECT pg_temp.run_case(64,'catalog','Article lookup 14','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=14','00000');
-- 065: catalog / Article lookup 15
SELECT pg_temp.run_case(65,'catalog','Article lookup 15','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=15','00000');
-- 066: catalog / Article lookup 16
SELECT pg_temp.run_case(66,'catalog','Article lookup 16','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=16','00000');
-- 067: catalog / Article lookup 17
SELECT pg_temp.run_case(67,'catalog','Article lookup 17','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=17','00000');
-- 068: catalog / Article lookup 18
SELECT pg_temp.run_case(68,'catalog','Article lookup 18','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=18','00000');
-- 069: catalog / Article lookup 19
SELECT pg_temp.run_case(69,'catalog','Article lookup 19','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=19','00000');
-- 070: catalog / Article lookup 20
SELECT pg_temp.run_case(70,'catalog','Article lookup 20','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=20','00000');
-- 071: catalog / Article lookup 21
SELECT pg_temp.run_case(71,'catalog','Article lookup 21','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=21','00000');
-- 072: catalog / Article lookup 22
SELECT pg_temp.run_case(72,'catalog','Article lookup 22','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=22','00000');
-- 073: catalog / Article lookup 23
SELECT pg_temp.run_case(73,'catalog','Article lookup 23','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=23','00000');
-- 074: catalog / Article lookup 24
SELECT pg_temp.run_case(74,'catalog','Article lookup 24','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=24','00000');
-- 075: catalog / Article lookup 25
SELECT pg_temp.run_case(75,'catalog','Article lookup 25','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=25','00000');
-- 076: catalog / Article lookup 26
SELECT pg_temp.run_case(76,'catalog','Article lookup 26','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=26','00000');
-- 077: catalog / Article lookup 27
SELECT pg_temp.run_case(77,'catalog','Article lookup 27','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=27','00000');
-- 078: catalog / Article lookup 28
SELECT pg_temp.run_case(78,'catalog','Article lookup 28','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=28','00000');
-- 079: catalog / Article lookup 29
SELECT pg_temp.run_case(79,'catalog','Article lookup 29','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=29','00000');
-- 080: catalog / Article lookup 30
SELECT pg_temp.run_case(80,'catalog','Article lookup 30','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=30','00000');
-- 081: catalog / Article lookup 31
SELECT pg_temp.run_case(81,'catalog','Article lookup 31','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=31','00000');
-- 082: catalog / Article lookup 32
SELECT pg_temp.run_case(82,'catalog','Article lookup 32','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=32','00000');
-- 083: catalog / Article lookup 33
SELECT pg_temp.run_case(83,'catalog','Article lookup 33','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=33','00000');
-- 084: catalog / Article lookup 34
SELECT pg_temp.run_case(84,'catalog','Article lookup 34','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=34','00000');
-- 085: catalog / Article lookup 35
SELECT pg_temp.run_case(85,'catalog','Article lookup 35','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=35','00000');
-- 086: catalog / Article lookup 36
SELECT pg_temp.run_case(86,'catalog','Article lookup 36','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=36','00000');
-- 087: catalog / Article lookup 37
SELECT pg_temp.run_case(87,'catalog','Article lookup 37','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=37','00000');
-- 088: catalog / Article lookup 38
SELECT pg_temp.run_case(88,'catalog','Article lookup 38','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=38','00000');
-- 089: catalog / Article lookup 39
SELECT pg_temp.run_case(89,'catalog','Article lookup 39','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=39','00000');
-- 090: catalog / Article lookup 40
SELECT pg_temp.run_case(90,'catalog','Article lookup 40','SELECT count(*)=1 AND bool_and(p.name<>'''' AND p.status=''ACTIVE'') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n=40','00000');
-- 091: catalog / Category page 1
SELECT pg_temp.run_case(91,'catalog','Category page 1','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=1) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=1)) FROM page','00000');
-- 092: catalog / Colour page 1
SELECT pg_temp.run_case(92,'catalog','Colour page 1','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=1) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=1)) FROM page','00000');
-- 093: catalog / Name search 1
SELECT pg_temp.run_case(93,'catalog','Name search 1','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=1), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 094: catalog / Category page 2
SELECT pg_temp.run_case(94,'catalog','Category page 2','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=2) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=2)) FROM page','00000');
-- 095: catalog / Colour page 2
SELECT pg_temp.run_case(95,'catalog','Colour page 2','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=2) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=2)) FROM page','00000');
-- 096: catalog / Name search 2
SELECT pg_temp.run_case(96,'catalog','Name search 2','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=2), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 097: catalog / Category page 3
SELECT pg_temp.run_case(97,'catalog','Category page 3','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=3) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=3)) FROM page','00000');
-- 098: catalog / Colour page 3
SELECT pg_temp.run_case(98,'catalog','Colour page 3','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=3) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=3)) FROM page','00000');
-- 099: catalog / Name search 3
SELECT pg_temp.run_case(99,'catalog','Name search 3','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=3), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 100: catalog / Category page 4
SELECT pg_temp.run_case(100,'catalog','Category page 4','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=4) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=4)) FROM page','00000');
\echo Completed 100 of 500 checks
-- 101: catalog / Colour page 4
SELECT pg_temp.run_case(101,'catalog','Colour page 4','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=4) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=4)) FROM page','00000');
-- 102: catalog / Name search 4
SELECT pg_temp.run_case(102,'catalog','Name search 4','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=4), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 103: catalog / Category page 5
SELECT pg_temp.run_case(103,'catalog','Category page 5','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=5) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=5)) FROM page','00000');
-- 104: catalog / Colour page 5
SELECT pg_temp.run_case(104,'catalog','Colour page 5','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=5) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=5)) FROM page','00000');
-- 105: catalog / Name search 5
SELECT pg_temp.run_case(105,'catalog','Name search 5','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=5), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 106: catalog / Category page 6
SELECT pg_temp.run_case(106,'catalog','Category page 6','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=6) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=6)) FROM page','00000');
-- 107: catalog / Colour page 6
SELECT pg_temp.run_case(107,'catalog','Colour page 6','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=6) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=6)) FROM page','00000');
-- 108: catalog / Name search 6
SELECT pg_temp.run_case(108,'catalog','Name search 6','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=6), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 109: catalog / Category page 7
SELECT pg_temp.run_case(109,'catalog','Category page 7','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=7) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=7)) FROM page','00000');
-- 110: catalog / Colour page 7
SELECT pg_temp.run_case(110,'catalog','Colour page 7','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=7) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=7)) FROM page','00000');
-- 111: catalog / Name search 7
SELECT pg_temp.run_case(111,'catalog','Name search 7','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=7), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 112: catalog / Category page 8
SELECT pg_temp.run_case(112,'catalog','Category page 8','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=8) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=8)) FROM page','00000');
-- 113: catalog / Colour page 8
SELECT pg_temp.run_case(113,'catalog','Colour page 8','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=8) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=8)) FROM page','00000');
-- 114: catalog / Name search 8
SELECT pg_temp.run_case(114,'catalog','Name search 8','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=8), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 115: catalog / Category page 9
SELECT pg_temp.run_case(115,'catalog','Category page 9','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=9) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=9)) FROM page','00000');
-- 116: catalog / Colour page 9
SELECT pg_temp.run_case(116,'catalog','Colour page 9','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=9) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=9)) FROM page','00000');
-- 117: catalog / Name search 9
SELECT pg_temp.run_case(117,'catalog','Name search 9','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=9), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 118: catalog / Category page 10
SELECT pg_temp.run_case(118,'catalog','Category page 10','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=10) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=10)) FROM page','00000');
-- 119: catalog / Colour page 10
SELECT pg_temp.run_case(119,'catalog','Colour page 10','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=10) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=10)) FROM page','00000');
-- 120: catalog / Name search 10
SELECT pg_temp.run_case(120,'catalog','Name search 10','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=10), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 121: catalog / Category page 11
SELECT pg_temp.run_case(121,'catalog','Category page 11','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=11) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=11)) FROM page','00000');
-- 122: catalog / Colour page 11
SELECT pg_temp.run_case(122,'catalog','Colour page 11','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=11) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=11)) FROM page','00000');
-- 123: catalog / Name search 11
SELECT pg_temp.run_case(123,'catalog','Name search 11','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=11), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 124: catalog / Category page 12
SELECT pg_temp.run_case(124,'catalog','Category page 12','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=12) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=12)) FROM page','00000');
-- 125: catalog / Colour page 12
SELECT pg_temp.run_case(125,'catalog','Colour page 12','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=12) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=12)) FROM page','00000');
-- 126: catalog / Name search 12
SELECT pg_temp.run_case(126,'catalog','Name search 12','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=12), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 127: catalog / Category page 13
SELECT pg_temp.run_case(127,'catalog','Category page 13','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=13) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=13)) FROM page','00000');
-- 128: catalog / Colour page 13
SELECT pg_temp.run_case(128,'catalog','Colour page 13','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=13) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=13)) FROM page','00000');
-- 129: catalog / Name search 13
SELECT pg_temp.run_case(129,'catalog','Name search 13','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=13), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 130: catalog / Category page 14
SELECT pg_temp.run_case(130,'catalog','Category page 14','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=14) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=14)) FROM page','00000');
-- 131: catalog / Colour page 14
SELECT pg_temp.run_case(131,'catalog','Colour page 14','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=14) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=14)) FROM page','00000');
-- 132: catalog / Name search 14
SELECT pg_temp.run_case(132,'catalog','Name search 14','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=14), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 133: catalog / Category page 15
SELECT pg_temp.run_case(133,'catalog','Category page 15','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=15) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=15)) FROM page','00000');
-- 134: catalog / Colour page 15
SELECT pg_temp.run_case(134,'catalog','Colour page 15','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=15) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=15)) FROM page','00000');
-- 135: catalog / Name search 15
SELECT pg_temp.run_case(135,'catalog','Name search 15','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=15), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 136: catalog / Category page 16
SELECT pg_temp.run_case(136,'catalog','Category page 16','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=16) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=16)) FROM page','00000');
-- 137: catalog / Colour page 16
SELECT pg_temp.run_case(137,'catalog','Colour page 16','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=16) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=16)) FROM page','00000');
-- 138: catalog / Name search 16
SELECT pg_temp.run_case(138,'catalog','Name search 16','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=16), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 139: catalog / Category page 17
SELECT pg_temp.run_case(139,'catalog','Category page 17','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=17) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=17)) FROM page','00000');
-- 140: catalog / Colour page 17
SELECT pg_temp.run_case(140,'catalog','Colour page 17','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=17) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=17)) FROM page','00000');
-- 141: catalog / Name search 17
SELECT pg_temp.run_case(141,'catalog','Name search 17','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=17), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 142: catalog / Category page 18
SELECT pg_temp.run_case(142,'catalog','Category page 18','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=18) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=18)) FROM page','00000');
-- 143: catalog / Colour page 18
SELECT pg_temp.run_case(143,'catalog','Colour page 18','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=18) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=18)) FROM page','00000');
-- 144: catalog / Name search 18
SELECT pg_temp.run_case(144,'catalog','Name search 18','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=18), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 145: catalog / Category page 19
SELECT pg_temp.run_case(145,'catalog','Category page 19','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=19) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=19)) FROM page','00000');
-- 146: catalog / Colour page 19
SELECT pg_temp.run_case(146,'catalog','Colour page 19','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=19) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=19)) FROM page','00000');
-- 147: catalog / Name search 19
SELECT pg_temp.run_case(147,'catalog','Name search 19','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=19), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
-- 148: catalog / Category page 20
SELECT pg_temp.run_case(148,'catalog','Category page 20','WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n=20) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n=20)) FROM page','00000');
-- 149: catalog / Colour page 20
SELECT pg_temp.run_case(149,'catalog','Colour page 20','WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n=20) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n=20)) FROM page','00000');
-- 150: catalog / Name search 20
SELECT pg_temp.run_case(150,'catalog','Name search 20','WITH term AS(SELECT split_part(lower(name),'' '',1) AS word FROM sample_products WHERE n=20), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE ''%''||t.word||''%'' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page','00000');
\echo Completed 150 of 500 checks
-- 151: inventory / Size options 1
SELECT pg_temp.run_case(151,'inventory','Size options 1','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=1)','00000');
-- 152: inventory / Size options 2
SELECT pg_temp.run_case(152,'inventory','Size options 2','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=2)','00000');
-- 153: inventory / Size options 3
SELECT pg_temp.run_case(153,'inventory','Size options 3','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=3)','00000');
-- 154: inventory / Size options 4
SELECT pg_temp.run_case(154,'inventory','Size options 4','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=4)','00000');
-- 155: inventory / Size options 5
SELECT pg_temp.run_case(155,'inventory','Size options 5','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=5)','00000');
-- 156: inventory / Size options 6
SELECT pg_temp.run_case(156,'inventory','Size options 6','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=6)','00000');
-- 157: inventory / Size options 7
SELECT pg_temp.run_case(157,'inventory','Size options 7','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=7)','00000');
-- 158: inventory / Size options 8
SELECT pg_temp.run_case(158,'inventory','Size options 8','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=8)','00000');
-- 159: inventory / Size options 9
SELECT pg_temp.run_case(159,'inventory','Size options 9','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=9)','00000');
-- 160: inventory / Size options 10
SELECT pg_temp.run_case(160,'inventory','Size options 10','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=10)','00000');
-- 161: inventory / Size options 11
SELECT pg_temp.run_case(161,'inventory','Size options 11','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=11)','00000');
-- 162: inventory / Size options 12
SELECT pg_temp.run_case(162,'inventory','Size options 12','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=12)','00000');
-- 163: inventory / Size options 13
SELECT pg_temp.run_case(163,'inventory','Size options 13','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=13)','00000');
-- 164: inventory / Size options 14
SELECT pg_temp.run_case(164,'inventory','Size options 14','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=14)','00000');
-- 165: inventory / Size options 15
SELECT pg_temp.run_case(165,'inventory','Size options 15','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=15)','00000');
-- 166: inventory / Size options 16
SELECT pg_temp.run_case(166,'inventory','Size options 16','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=16)','00000');
-- 167: inventory / Size options 17
SELECT pg_temp.run_case(167,'inventory','Size options 17','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=17)','00000');
-- 168: inventory / Size options 18
SELECT pg_temp.run_case(168,'inventory','Size options 18','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=18)','00000');
-- 169: inventory / Size options 19
SELECT pg_temp.run_case(169,'inventory','Size options 19','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=19)','00000');
-- 170: inventory / Size options 20
SELECT pg_temp.run_case(170,'inventory','Size options 20','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=20)','00000');
-- 171: inventory / Size options 21
SELECT pg_temp.run_case(171,'inventory','Size options 21','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=21)','00000');
-- 172: inventory / Size options 22
SELECT pg_temp.run_case(172,'inventory','Size options 22','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=22)','00000');
-- 173: inventory / Size options 23
SELECT pg_temp.run_case(173,'inventory','Size options 23','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=23)','00000');
-- 174: inventory / Size options 24
SELECT pg_temp.run_case(174,'inventory','Size options 24','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=24)','00000');
-- 175: inventory / Size options 25
SELECT pg_temp.run_case(175,'inventory','Size options 25','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=25)','00000');
-- 176: inventory / Size options 26
SELECT pg_temp.run_case(176,'inventory','Size options 26','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=26)','00000');
-- 177: inventory / Size options 27
SELECT pg_temp.run_case(177,'inventory','Size options 27','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=27)','00000');
-- 178: inventory / Size options 28
SELECT pg_temp.run_case(178,'inventory','Size options 28','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=28)','00000');
-- 179: inventory / Size options 29
SELECT pg_temp.run_case(179,'inventory','Size options 29','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=29)','00000');
-- 180: inventory / Size options 30
SELECT pg_temp.run_case(180,'inventory','Size options 30','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=30)','00000');
-- 181: inventory / Size options 31
SELECT pg_temp.run_case(181,'inventory','Size options 31','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=31)','00000');
-- 182: inventory / Size options 32
SELECT pg_temp.run_case(182,'inventory','Size options 32','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=32)','00000');
-- 183: inventory / Size options 33
SELECT pg_temp.run_case(183,'inventory','Size options 33','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=33)','00000');
-- 184: inventory / Size options 34
SELECT pg_temp.run_case(184,'inventory','Size options 34','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=34)','00000');
-- 185: inventory / Size options 35
SELECT pg_temp.run_case(185,'inventory','Size options 35','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=35)','00000');
-- 186: inventory / Size options 36
SELECT pg_temp.run_case(186,'inventory','Size options 36','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=36)','00000');
-- 187: inventory / Size options 37
SELECT pg_temp.run_case(187,'inventory','Size options 37','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=37)','00000');
-- 188: inventory / Size options 38
SELECT pg_temp.run_case(188,'inventory','Size options 38','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=38)','00000');
-- 189: inventory / Size options 39
SELECT pg_temp.run_case(189,'inventory','Size options 39','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=39)','00000');
-- 190: inventory / Size options 40
SELECT pg_temp.run_case(190,'inventory','Size options 40','SELECT count(*)>=1 AND bool_and(s.label<>'''' AND v.stock_quantity>=0 AND v.currency_code=''VND'') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n=40)','00000');
-- 191: inventory / Unique SKU lookup 1
SELECT pg_temp.run_case(191,'inventory','Unique SKU lookup 1','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=1) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 192: inventory / Available size page 1
SELECT pg_temp.run_case(192,'inventory','Available size page 1','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=1) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 193: inventory / Price sorting 1
SELECT pg_temp.run_case(193,'inventory','Price sorting 1','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=1) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 194: inventory / Unique SKU lookup 2
SELECT pg_temp.run_case(194,'inventory','Unique SKU lookup 2','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=2) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 195: inventory / Available size page 2
SELECT pg_temp.run_case(195,'inventory','Available size page 2','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=2) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 196: inventory / Price sorting 2
SELECT pg_temp.run_case(196,'inventory','Price sorting 2','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=2) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 197: inventory / Unique SKU lookup 3
SELECT pg_temp.run_case(197,'inventory','Unique SKU lookup 3','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=3) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 198: inventory / Available size page 3
SELECT pg_temp.run_case(198,'inventory','Available size page 3','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=3) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 199: inventory / Price sorting 3
SELECT pg_temp.run_case(199,'inventory','Price sorting 3','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=3) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 200: inventory / Unique SKU lookup 4
SELECT pg_temp.run_case(200,'inventory','Unique SKU lookup 4','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=4) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
\echo Completed 200 of 500 checks
-- 201: inventory / Available size page 4
SELECT pg_temp.run_case(201,'inventory','Available size page 4','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=4) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 202: inventory / Price sorting 4
SELECT pg_temp.run_case(202,'inventory','Price sorting 4','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=4) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 203: inventory / Unique SKU lookup 5
SELECT pg_temp.run_case(203,'inventory','Unique SKU lookup 5','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=5) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 204: inventory / Available size page 5
SELECT pg_temp.run_case(204,'inventory','Available size page 5','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=5) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 205: inventory / Price sorting 5
SELECT pg_temp.run_case(205,'inventory','Price sorting 5','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=5) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 206: inventory / Unique SKU lookup 6
SELECT pg_temp.run_case(206,'inventory','Unique SKU lookup 6','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=6) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 207: inventory / Available size page 6
SELECT pg_temp.run_case(207,'inventory','Available size page 6','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=6) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 208: inventory / Price sorting 6
SELECT pg_temp.run_case(208,'inventory','Price sorting 6','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=6) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 209: inventory / Unique SKU lookup 7
SELECT pg_temp.run_case(209,'inventory','Unique SKU lookup 7','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=7) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 210: inventory / Available size page 7
SELECT pg_temp.run_case(210,'inventory','Available size page 7','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=7) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 211: inventory / Price sorting 7
SELECT pg_temp.run_case(211,'inventory','Price sorting 7','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=7) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 212: inventory / Unique SKU lookup 8
SELECT pg_temp.run_case(212,'inventory','Unique SKU lookup 8','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=8) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 213: inventory / Available size page 8
SELECT pg_temp.run_case(213,'inventory','Available size page 8','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=8) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 214: inventory / Price sorting 8
SELECT pg_temp.run_case(214,'inventory','Price sorting 8','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=8) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 215: inventory / Unique SKU lookup 9
SELECT pg_temp.run_case(215,'inventory','Unique SKU lookup 9','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=9) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 216: inventory / Available size page 9
SELECT pg_temp.run_case(216,'inventory','Available size page 9','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=9) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 217: inventory / Price sorting 9
SELECT pg_temp.run_case(217,'inventory','Price sorting 9','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=9) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 218: inventory / Unique SKU lookup 10
SELECT pg_temp.run_case(218,'inventory','Unique SKU lookup 10','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=10) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 219: inventory / Available size page 10
SELECT pg_temp.run_case(219,'inventory','Available size page 10','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=10) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 220: inventory / Price sorting 10
SELECT pg_temp.run_case(220,'inventory','Price sorting 10','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=10) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 221: inventory / Unique SKU lookup 11
SELECT pg_temp.run_case(221,'inventory','Unique SKU lookup 11','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=11) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 222: inventory / Available size page 11
SELECT pg_temp.run_case(222,'inventory','Available size page 11','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=11) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 223: inventory / Price sorting 11
SELECT pg_temp.run_case(223,'inventory','Price sorting 11','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=11) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 224: inventory / Unique SKU lookup 12
SELECT pg_temp.run_case(224,'inventory','Unique SKU lookup 12','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=12) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 225: inventory / Available size page 12
SELECT pg_temp.run_case(225,'inventory','Available size page 12','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=12) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 226: inventory / Price sorting 12
SELECT pg_temp.run_case(226,'inventory','Price sorting 12','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=12) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 227: inventory / Unique SKU lookup 13
SELECT pg_temp.run_case(227,'inventory','Unique SKU lookup 13','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=13) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 228: inventory / Available size page 13
SELECT pg_temp.run_case(228,'inventory','Available size page 13','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=13) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 229: inventory / Price sorting 13
SELECT pg_temp.run_case(229,'inventory','Price sorting 13','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=13) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 230: inventory / Unique SKU lookup 14
SELECT pg_temp.run_case(230,'inventory','Unique SKU lookup 14','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=14) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 231: inventory / Available size page 14
SELECT pg_temp.run_case(231,'inventory','Available size page 14','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=14) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 232: inventory / Price sorting 14
SELECT pg_temp.run_case(232,'inventory','Price sorting 14','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=14) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 233: inventory / Unique SKU lookup 15
SELECT pg_temp.run_case(233,'inventory','Unique SKU lookup 15','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=15) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 234: inventory / Available size page 15
SELECT pg_temp.run_case(234,'inventory','Available size page 15','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=15) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 235: inventory / Price sorting 15
SELECT pg_temp.run_case(235,'inventory','Price sorting 15','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=15) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 236: inventory / Unique SKU lookup 16
SELECT pg_temp.run_case(236,'inventory','Unique SKU lookup 16','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=16) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 237: inventory / Available size page 16
SELECT pg_temp.run_case(237,'inventory','Available size page 16','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=16) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 238: inventory / Price sorting 16
SELECT pg_temp.run_case(238,'inventory','Price sorting 16','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=16) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 239: inventory / Unique SKU lookup 17
SELECT pg_temp.run_case(239,'inventory','Unique SKU lookup 17','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=17) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 240: inventory / Available size page 17
SELECT pg_temp.run_case(240,'inventory','Available size page 17','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=17) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 241: inventory / Price sorting 17
SELECT pg_temp.run_case(241,'inventory','Price sorting 17','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=17) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 242: inventory / Unique SKU lookup 18
SELECT pg_temp.run_case(242,'inventory','Unique SKU lookup 18','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=18) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 243: inventory / Available size page 18
SELECT pg_temp.run_case(243,'inventory','Available size page 18','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=18) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 244: inventory / Price sorting 18
SELECT pg_temp.run_case(244,'inventory','Price sorting 18','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=18) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 245: inventory / Unique SKU lookup 19
SELECT pg_temp.run_case(245,'inventory','Unique SKU lookup 19','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=19) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 246: inventory / Available size page 19
SELECT pg_temp.run_case(246,'inventory','Available size page 19','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=19) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 247: inventory / Price sorting 19
SELECT pg_temp.run_case(247,'inventory','Price sorting 19','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=19) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
-- 248: inventory / Unique SKU lookup 20
SELECT pg_temp.run_case(248,'inventory','Unique SKU lookup 20','WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=20) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)','00000');
-- 249: inventory / Available size page 20
SELECT pg_temp.run_case(249,'inventory','Available size page 20','SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=20) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q','00000');
-- 250: inventory / Price sorting 20
SELECT pg_temp.run_case(250,'inventory','Price sorting 20','WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n=20) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page','00000');
\echo Completed 250 of 500 checks
-- 251: history / Customer purchase timeline 1
SELECT pg_temp.run_case(251,'history','Customer purchase timeline 1','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=1) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 252: history / Article purchase history 1
SELECT pg_temp.run_case(252,'history','Article purchase history 1','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=1) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 253: history / Customer purchase timeline 2
SELECT pg_temp.run_case(253,'history','Customer purchase timeline 2','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=2) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 254: history / Article purchase history 2
SELECT pg_temp.run_case(254,'history','Article purchase history 2','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=2) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 255: history / Customer purchase timeline 3
SELECT pg_temp.run_case(255,'history','Customer purchase timeline 3','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=3) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 256: history / Article purchase history 3
SELECT pg_temp.run_case(256,'history','Article purchase history 3','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=3) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 257: history / Customer purchase timeline 4
SELECT pg_temp.run_case(257,'history','Customer purchase timeline 4','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=4) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 258: history / Article purchase history 4
SELECT pg_temp.run_case(258,'history','Article purchase history 4','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=4) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 259: history / Customer purchase timeline 5
SELECT pg_temp.run_case(259,'history','Customer purchase timeline 5','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=5) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 260: history / Article purchase history 5
SELECT pg_temp.run_case(260,'history','Article purchase history 5','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=5) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 261: history / Customer purchase timeline 6
SELECT pg_temp.run_case(261,'history','Customer purchase timeline 6','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=6) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 262: history / Article purchase history 6
SELECT pg_temp.run_case(262,'history','Article purchase history 6','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=6) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 263: history / Customer purchase timeline 7
SELECT pg_temp.run_case(263,'history','Customer purchase timeline 7','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=7) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 264: history / Article purchase history 7
SELECT pg_temp.run_case(264,'history','Article purchase history 7','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=7) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 265: history / Customer purchase timeline 8
SELECT pg_temp.run_case(265,'history','Customer purchase timeline 8','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=8) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 266: history / Article purchase history 8
SELECT pg_temp.run_case(266,'history','Article purchase history 8','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=8) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 267: history / Customer purchase timeline 9
SELECT pg_temp.run_case(267,'history','Customer purchase timeline 9','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=9) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 268: history / Article purchase history 9
SELECT pg_temp.run_case(268,'history','Article purchase history 9','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=9) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 269: history / Customer purchase timeline 10
SELECT pg_temp.run_case(269,'history','Customer purchase timeline 10','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=10) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 270: history / Article purchase history 10
SELECT pg_temp.run_case(270,'history','Article purchase history 10','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=10) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 271: history / Customer purchase timeline 11
SELECT pg_temp.run_case(271,'history','Customer purchase timeline 11','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=11) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 272: history / Article purchase history 11
SELECT pg_temp.run_case(272,'history','Article purchase history 11','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=11) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 273: history / Customer purchase timeline 12
SELECT pg_temp.run_case(273,'history','Customer purchase timeline 12','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=12) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 274: history / Article purchase history 12
SELECT pg_temp.run_case(274,'history','Article purchase history 12','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=12) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 275: history / Customer purchase timeline 13
SELECT pg_temp.run_case(275,'history','Customer purchase timeline 13','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=13) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 276: history / Article purchase history 13
SELECT pg_temp.run_case(276,'history','Article purchase history 13','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=13) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 277: history / Customer purchase timeline 14
SELECT pg_temp.run_case(277,'history','Customer purchase timeline 14','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=14) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 278: history / Article purchase history 14
SELECT pg_temp.run_case(278,'history','Article purchase history 14','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=14) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 279: history / Customer purchase timeline 15
SELECT pg_temp.run_case(279,'history','Customer purchase timeline 15','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=15) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 280: history / Article purchase history 15
SELECT pg_temp.run_case(280,'history','Article purchase history 15','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=15) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 281: history / Customer purchase timeline 16
SELECT pg_temp.run_case(281,'history','Customer purchase timeline 16','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=16) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 282: history / Article purchase history 16
SELECT pg_temp.run_case(282,'history','Article purchase history 16','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=16) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 283: history / Customer purchase timeline 17
SELECT pg_temp.run_case(283,'history','Customer purchase timeline 17','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=17) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 284: history / Article purchase history 17
SELECT pg_temp.run_case(284,'history','Article purchase history 17','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=17) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 285: history / Customer purchase timeline 18
SELECT pg_temp.run_case(285,'history','Customer purchase timeline 18','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=18) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 286: history / Article purchase history 18
SELECT pg_temp.run_case(286,'history','Article purchase history 18','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=18) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 287: history / Customer purchase timeline 19
SELECT pg_temp.run_case(287,'history','Customer purchase timeline 19','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=19) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 288: history / Article purchase history 19
SELECT pg_temp.run_case(288,'history','Article purchase history 19','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=19) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 289: history / Customer purchase timeline 20
SELECT pg_temp.run_case(289,'history','Customer purchase timeline 20','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=20) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 290: history / Article purchase history 20
SELECT pg_temp.run_case(290,'history','Article purchase history 20','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=20) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 291: history / Customer purchase timeline 21
SELECT pg_temp.run_case(291,'history','Customer purchase timeline 21','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=21) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 292: history / Article purchase history 21
SELECT pg_temp.run_case(292,'history','Article purchase history 21','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=21) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 293: history / Customer purchase timeline 22
SELECT pg_temp.run_case(293,'history','Customer purchase timeline 22','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=22) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 294: history / Article purchase history 22
SELECT pg_temp.run_case(294,'history','Article purchase history 22','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=22) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 295: history / Customer purchase timeline 23
SELECT pg_temp.run_case(295,'history','Customer purchase timeline 23','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=23) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 296: history / Article purchase history 23
SELECT pg_temp.run_case(296,'history','Article purchase history 23','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=23) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 297: history / Customer purchase timeline 24
SELECT pg_temp.run_case(297,'history','Customer purchase timeline 24','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=24) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 298: history / Article purchase history 24
SELECT pg_temp.run_case(298,'history','Article purchase history 24','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=24) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 299: history / Customer purchase timeline 25
SELECT pg_temp.run_case(299,'history','Customer purchase timeline 25','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=25) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 300: history / Article purchase history 25
SELECT pg_temp.run_case(300,'history','Article purchase history 25','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=25) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
\echo Completed 300 of 500 checks
-- 301: history / Customer purchase timeline 26
SELECT pg_temp.run_case(301,'history','Customer purchase timeline 26','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=26) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 302: history / Article purchase history 26
SELECT pg_temp.run_case(302,'history','Article purchase history 26','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=26) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 303: history / Customer purchase timeline 27
SELECT pg_temp.run_case(303,'history','Customer purchase timeline 27','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=27) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 304: history / Article purchase history 27
SELECT pg_temp.run_case(304,'history','Article purchase history 27','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=27) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 305: history / Customer purchase timeline 28
SELECT pg_temp.run_case(305,'history','Customer purchase timeline 28','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=28) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 306: history / Article purchase history 28
SELECT pg_temp.run_case(306,'history','Article purchase history 28','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=28) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 307: history / Customer purchase timeline 29
SELECT pg_temp.run_case(307,'history','Customer purchase timeline 29','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=29) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 308: history / Article purchase history 29
SELECT pg_temp.run_case(308,'history','Article purchase history 29','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=29) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 309: history / Customer purchase timeline 30
SELECT pg_temp.run_case(309,'history','Customer purchase timeline 30','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=30) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 310: history / Article purchase history 30
SELECT pg_temp.run_case(310,'history','Article purchase history 30','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=30) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 311: history / Customer purchase timeline 31
SELECT pg_temp.run_case(311,'history','Customer purchase timeline 31','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=31) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 312: history / Article purchase history 31
SELECT pg_temp.run_case(312,'history','Article purchase history 31','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=31) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 313: history / Customer purchase timeline 32
SELECT pg_temp.run_case(313,'history','Customer purchase timeline 32','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=32) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 314: history / Article purchase history 32
SELECT pg_temp.run_case(314,'history','Article purchase history 32','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=32) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 315: history / Customer purchase timeline 33
SELECT pg_temp.run_case(315,'history','Customer purchase timeline 33','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=33) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 316: history / Article purchase history 33
SELECT pg_temp.run_case(316,'history','Article purchase history 33','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=33) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 317: history / Customer purchase timeline 34
SELECT pg_temp.run_case(317,'history','Customer purchase timeline 34','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=34) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 318: history / Article purchase history 34
SELECT pg_temp.run_case(318,'history','Article purchase history 34','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=34) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 319: history / Customer purchase timeline 35
SELECT pg_temp.run_case(319,'history','Customer purchase timeline 35','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=35) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 320: history / Article purchase history 35
SELECT pg_temp.run_case(320,'history','Article purchase history 35','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=35) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 321: history / Customer purchase timeline 36
SELECT pg_temp.run_case(321,'history','Customer purchase timeline 36','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=36) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 322: history / Article purchase history 36
SELECT pg_temp.run_case(322,'history','Article purchase history 36','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=36) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 323: history / Customer purchase timeline 37
SELECT pg_temp.run_case(323,'history','Customer purchase timeline 37','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=37) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 324: history / Article purchase history 37
SELECT pg_temp.run_case(324,'history','Article purchase history 37','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=37) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 325: history / Customer purchase timeline 38
SELECT pg_temp.run_case(325,'history','Customer purchase timeline 38','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=38) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 326: history / Article purchase history 38
SELECT pg_temp.run_case(326,'history','Article purchase history 38','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=38) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 327: history / Customer purchase timeline 39
SELECT pg_temp.run_case(327,'history','Customer purchase timeline 39','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=39) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 328: history / Article purchase history 39
SELECT pg_temp.run_case(328,'history','Article purchase history 39','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=39) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 329: history / Customer purchase timeline 40
SELECT pg_temp.run_case(329,'history','Customer purchase timeline 40','WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n=40) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page','00000');
-- 330: history / Article purchase history 40
SELECT pg_temp.run_case(330,'history','Article purchase history 40','SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ ''^[0-9]{10}$'') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n=40) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id','00000');
-- 331: history / Removed article history 1
SELECT pg_temp.run_case(331,'history','Removed article history 1','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=1) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=1) LIMIT 20) h','00000');
-- 332: history / Removed article history 2
SELECT pg_temp.run_case(332,'history','Removed article history 2','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=2) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=2) LIMIT 20) h','00000');
-- 333: history / Removed article history 3
SELECT pg_temp.run_case(333,'history','Removed article history 3','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=3) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=3) LIMIT 20) h','00000');
-- 334: history / Removed article history 4
SELECT pg_temp.run_case(334,'history','Removed article history 4','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=4) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=4) LIMIT 20) h','00000');
-- 335: history / Removed article history 5
SELECT pg_temp.run_case(335,'history','Removed article history 5','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=5) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=5) LIMIT 20) h','00000');
-- 336: history / Removed article history 6
SELECT pg_temp.run_case(336,'history','Removed article history 6','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=6) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=6) LIMIT 20) h','00000');
-- 337: history / Removed article history 7
SELECT pg_temp.run_case(337,'history','Removed article history 7','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=7) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=7) LIMIT 20) h','00000');
-- 338: history / Removed article history 8
SELECT pg_temp.run_case(338,'history','Removed article history 8','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=8) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=8) LIMIT 20) h','00000');
-- 339: history / Removed article history 9
SELECT pg_temp.run_case(339,'history','Removed article history 9','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=9) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=9) LIMIT 20) h','00000');
-- 340: history / Removed article history 10
SELECT pg_temp.run_case(340,'history','Removed article history 10','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=10) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=10) LIMIT 20) h','00000');
-- 341: history / Removed article history 11
SELECT pg_temp.run_case(341,'history','Removed article history 11','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=11) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=11) LIMIT 20) h','00000');
-- 342: history / Removed article history 12
SELECT pg_temp.run_case(342,'history','Removed article history 12','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=12) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=12) LIMIT 20) h','00000');
-- 343: history / Removed article history 13
SELECT pg_temp.run_case(343,'history','Removed article history 13','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=13) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=13) LIMIT 20) h','00000');
-- 344: history / Removed article history 14
SELECT pg_temp.run_case(344,'history','Removed article history 14','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=14) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=14) LIMIT 20) h','00000');
-- 345: history / Removed article history 15
SELECT pg_temp.run_case(345,'history','Removed article history 15','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=15) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=15) LIMIT 20) h','00000');
-- 346: history / Removed article history 16
SELECT pg_temp.run_case(346,'history','Removed article history 16','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=16) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=16) LIMIT 20) h','00000');
-- 347: history / Removed article history 17
SELECT pg_temp.run_case(347,'history','Removed article history 17','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=17) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=17) LIMIT 20) h','00000');
-- 348: history / Removed article history 18
SELECT pg_temp.run_case(348,'history','Removed article history 18','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=18) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=18) LIMIT 20) h','00000');
-- 349: history / Removed article history 19
SELECT pg_temp.run_case(349,'history','Removed article history 19','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=19) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=19) LIMIT 20) h','00000');
-- 350: history / Removed article history 20
SELECT pg_temp.run_case(350,'history','Removed article history 20','SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n=20) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n=20) LIMIT 20) h','00000');
\echo Completed 350 of 500 checks
-- 351: analytics / Monthly sales report 1
SELECT pg_temp.run_case(351,'analytics','Monthly sales report 1','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>0))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 352: analytics / Monthly sales report 2
SELECT pg_temp.run_case(352,'analytics','Monthly sales report 2','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>1))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 353: analytics / Monthly sales report 3
SELECT pg_temp.run_case(353,'analytics','Monthly sales report 3','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>2))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 354: analytics / Monthly sales report 4
SELECT pg_temp.run_case(354,'analytics','Monthly sales report 4','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>3))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 355: analytics / Monthly sales report 5
SELECT pg_temp.run_case(355,'analytics','Monthly sales report 5','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>4))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 356: analytics / Monthly sales report 6
SELECT pg_temp.run_case(356,'analytics','Monthly sales report 6','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>5))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 357: analytics / Monthly sales report 7
SELECT pg_temp.run_case(357,'analytics','Monthly sales report 7','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>6))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 358: analytics / Monthly sales report 8
SELECT pg_temp.run_case(358,'analytics','Monthly sales report 8','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>7))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 359: analytics / Monthly sales report 9
SELECT pg_temp.run_case(359,'analytics','Monthly sales report 9','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>8))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 360: analytics / Monthly sales report 10
SELECT pg_temp.run_case(360,'analytics','Monthly sales report 10','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>9))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 361: analytics / Monthly sales report 11
SELECT pg_temp.run_case(361,'analytics','Monthly sales report 11','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>10))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 362: analytics / Monthly sales report 12
SELECT pg_temp.run_case(362,'analytics','Monthly sales report 12','WITH bounds AS(SELECT (DATE ''2018-10-01''+make_interval(months=>11))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval ''1 month'' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily','00000');
-- 363: analytics / Category inventory value 1
SELECT pg_temp.run_case(363,'analytics','Category inventory value 1','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 0)','00000');
-- 364: analytics / Category inventory value 2
SELECT pg_temp.run_case(364,'analytics','Category inventory value 2','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 1)','00000');
-- 365: analytics / Category inventory value 3
SELECT pg_temp.run_case(365,'analytics','Category inventory value 3','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 2)','00000');
-- 366: analytics / Category inventory value 4
SELECT pg_temp.run_case(366,'analytics','Category inventory value 4','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 3)','00000');
-- 367: analytics / Category inventory value 5
SELECT pg_temp.run_case(367,'analytics','Category inventory value 5','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 4)','00000');
-- 368: analytics / Category inventory value 6
SELECT pg_temp.run_case(368,'analytics','Category inventory value 6','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 5)','00000');
-- 369: analytics / Category inventory value 7
SELECT pg_temp.run_case(369,'analytics','Category inventory value 7','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 6)','00000');
-- 370: analytics / Category inventory value 8
SELECT pg_temp.run_case(370,'analytics','Category inventory value 8','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 7)','00000');
-- 371: analytics / Category inventory value 9
SELECT pg_temp.run_case(371,'analytics','Category inventory value 9','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 8)','00000');
-- 372: analytics / Category inventory value 10
SELECT pg_temp.run_case(372,'analytics','Category inventory value 10','SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET 9)','00000');
-- 373: analytics / Weekly channel report 1
SELECT pg_temp.run_case(373,'analytics','Weekly channel report 1','WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE ''2019-09-01''+0 AND purchased_on<DATE ''2019-09-01''+7 GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped','00000');
-- 374: analytics / Weekly channel report 2
SELECT pg_temp.run_case(374,'analytics','Weekly channel report 2','WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE ''2019-09-01''+7 AND purchased_on<DATE ''2019-09-01''+14 GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped','00000');
-- 375: analytics / Weekly channel report 3
SELECT pg_temp.run_case(375,'analytics','Weekly channel report 3','WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE ''2019-09-01''+14 AND purchased_on<DATE ''2019-09-01''+21 GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped','00000');
-- 376: analytics / Weekly channel report 4
SELECT pg_temp.run_case(376,'analytics','Weekly channel report 4','WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE ''2019-09-01''+21 AND purchased_on<DATE ''2019-09-01''+28 GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped','00000');
-- 377: analytics / Weekly channel report 5
SELECT pg_temp.run_case(377,'analytics','Weekly channel report 5','WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE ''2019-09-01''+28 AND purchased_on<DATE ''2019-09-01''+35 GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped','00000');
-- 378: analytics / Weekly channel report 6
SELECT pg_temp.run_case(378,'analytics','Weekly channel report 6','WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE ''2019-09-01''+35 AND purchased_on<DATE ''2019-09-01''+42 GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped','00000');
-- 379: analytics / Weekly channel report 7
SELECT pg_temp.run_case(379,'analytics','Weekly channel report 7','WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE ''2019-09-01''+42 AND purchased_on<DATE ''2019-09-01''+49 GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped','00000');
-- 380: analytics / Weekly channel report 8
SELECT pg_temp.run_case(380,'analytics','Weekly channel report 8','WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE ''2019-09-01''+49 AND purchased_on<DATE ''2019-09-01''+56 GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped','00000');

INSERT INTO users(id,email,password_hash,display_name) OVERRIDING SYSTEM VALUE VALUES
 (-9250001,'test500-one@example.invalid','test-only-never-authenticate','Fixture one'),
 (-9250002,'test500-two@example.invalid','test-only-never-authenticate','Fixture two');
INSERT INTO sizes(id,code,label) OVERRIDING SYSTEM VALUE VALUES(-9250070,'__TEST500_XS__','Fixture XS'),(-9250071,'__TEST500_M__','Fixture M');
INSERT INTO product_variants(id,product_id,size_id,sku,selling_price,currency_code,stock_quantity,is_active) OVERRIDING SYSTEM VALUE VALUES
 (-9250010,(SELECT id FROM sample_products WHERE n=1),-9250070,'TEST500-V1',100000,'VND',20,true),
 (-9250011,(SELECT id FROM sample_products WHERE n=1),-9250071,'TEST500-V2',100000,'VND',10,true);
INSERT INTO user_sessions(id,user_id,expires_at) VALUES
 ('00000000-0000-4000-8000-000000005001',-9250001,CURRENT_TIMESTAMP+interval '1 hour'),
 ('00000000-0000-4000-8000-000000005002',NULL,CURRENT_TIMESTAMP+interval '1 hour');
INSERT INTO addresses(id,user_id,recipient_name,phone,line1,city,country_code,is_default) OVERRIDING SYSTEM VALUE VALUES
 (-9250060,-9250001,'Fixture','0000000000','Test only','Test city','VN',true),
 (-9250061,-9250001,'Fixture','0000000000','Test only','Test city','VN',false);
INSERT INTO favorites(user_id,product_id) VALUES(-9250001,(SELECT id FROM sample_products WHERE n=1));
INSERT INTO carts(id,user_id,session_id) OVERRIDING SYSTEM VALUE VALUES
 (-9250020,-9250001,NULL),(-9250021,NULL,'00000000-0000-4000-8000-000000005002');
INSERT INTO cart_items(id,cart_id,variant_id,quantity) OVERRIDING SYSTEM VALUE VALUES
 (-9250030,-9250020,-9250010,2),(-9250031,-9250021,-9250010,1);
INSERT INTO orders(id,order_number,idempotency_key,user_id,currency_code,subtotal,discount_amount,shipping_amount,total_amount,shipping_address_snapshot) OVERRIDING SYSTEM VALUE VALUES
 (-9250040,'TEST500-ORDER','00000000-0000-4000-8000-000000008001',-9250001,'VND',200000,10000,10000,200000,'{"country_code":"VN","recipient_name":"Fixture"}');
INSERT INTO order_items(id,order_id,variant_id,product_name_snapshot,sku_snapshot,size_label_snapshot,colour_name_snapshot,unit_price,quantity) OVERRIDING SYSTEM VALUE VALUES
 (-9250050,-9250040,-9250010,'Fixture product','TEST500-V1','Fixture XS','Black',100000,2);
INSERT INTO recommendation_requests(id,user_id,placement,requested_limit,provider_version) VALUES
 ('00000000-0000-4000-8000-000000006001',-9250001,'HOME',5,'test500');
INSERT INTO recommendation_items(request_id,rank,product_id) VALUES
 ('00000000-0000-4000-8000-000000006001',1,(SELECT id FROM sample_products WHERE n=1)),
 ('00000000-0000-4000-8000-000000006001',2,(SELECT id FROM sample_products WHERE n=2));
INSERT INTO interaction_events(id,user_id,product_id,recommendation_request_id,event_type,occurred_at) VALUES
 ('00000000-0000-4000-8000-000000007001',-9250001,(SELECT id FROM sample_products WHERE n=1),'00000000-0000-4000-8000-000000006001','VIEW',CURRENT_TIMESTAMP);

-- 381: workflows / Normalized email lookup
SELECT pg_temp.run_case(381,'workflows','Normalized email lookup','SELECT count(*)=1 FROM users WHERE email=''test500-one@example.invalid'' AND id=-9250001','00000');
-- 382: workflows / Customer role default
SELECT pg_temp.run_case(382,'workflows','Customer role default','SELECT role=''CUSTOMER'' FROM users WHERE id=-9250001','00000');
-- 383: workflows / Address listing
SELECT pg_temp.run_case(383,'workflows','Address listing','SELECT count(*)=2 FROM addresses WHERE user_id=-9250001','00000');
-- 384: workflows / One default address
SELECT pg_temp.run_case(384,'workflows','One default address','SELECT count(*)=1 FROM addresses WHERE user_id=-9250001 AND is_default','00000');
-- 385: workflows / Authenticated session
SELECT pg_temp.run_case(385,'workflows','Authenticated session','SELECT user_id=-9250001 FROM user_sessions WHERE id=''00000000-0000-4000-8000-000000005001''','00000');
-- 386: workflows / Anonymous session
SELECT pg_temp.run_case(386,'workflows','Anonymous session','SELECT user_id IS NULL FROM user_sessions WHERE id=''00000000-0000-4000-8000-000000005002''','00000');
-- 387: workflows / Session expiry
SELECT pg_temp.run_case(387,'workflows','Session expiry','SELECT expires_at>created_at FROM user_sessions WHERE id=''00000000-0000-4000-8000-000000005001''','00000');
-- 388: workflows / Favorite lookup
SELECT pg_temp.run_case(388,'workflows','Favorite lookup','SELECT EXISTS(SELECT 1 FROM favorites WHERE user_id=-9250001 AND product_id=(SELECT id FROM sample_products WHERE n=1))','00000');
-- 389: workflows / Add favorite
SELECT pg_temp.run_case(389,'workflows','Add favorite','INSERT INTO favorites(user_id,product_id) VALUES(-9250002,(SELECT id FROM sample_products WHERE n=2)) RETURNING true','00000');
-- 390: workflows / Remove favorite
SELECT pg_temp.run_case(390,'workflows','Remove favorite','DELETE FROM favorites WHERE user_id=-9250002 AND product_id=(SELECT id FROM sample_products WHERE n=2) RETURNING true','00000');
-- 391: workflows / Create user session
SELECT pg_temp.run_case(391,'workflows','Create user session','INSERT INTO user_sessions(id,user_id,expires_at) VALUES(''00000000-0000-4000-8000-000000005003'',-9250002,CURRENT_TIMESTAMP+interval ''1 hour'') RETURNING user_id=-9250002','00000');
-- 392: workflows / Update display name
SELECT pg_temp.run_case(392,'workflows','Update display name','UPDATE users SET display_name=''Changed fixture'' WHERE id=-9250001 RETURNING display_name=''Changed fixture''','00000');
-- 393: workflows / User timestamp trigger
SELECT pg_temp.run_case(393,'workflows','User timestamp trigger','UPDATE users SET updated_at=''2000-01-01'' WHERE id=-9250001 RETURNING updated_at>''2000-01-01''::timestamptz','00000');
-- 394: workflows / Disable account
SELECT pg_temp.run_case(394,'workflows','Disable account','UPDATE users SET status=''DISABLED'' WHERE id=-9250001 RETURNING status=''DISABLED''','00000');
-- 395: workflows / Enable account
SELECT pg_temp.run_case(395,'workflows','Enable account','UPDATE users SET status=''ACTIVE'' WHERE id=-9250001 RETURNING status=''ACTIVE''','00000');
-- 396: workflows / Update address
SELECT pg_temp.run_case(396,'workflows','Update address','UPDATE addresses SET phone=''0000000001'' WHERE id=-9250060 RETURNING phone=''0000000001''','00000');
-- 397: workflows / Unset default address
SELECT pg_temp.run_case(397,'workflows','Unset default address','UPDATE addresses SET is_default=false WHERE id=-9250060 RETURNING NOT is_default','00000');
-- 398: workflows / Switch default address
SELECT pg_temp.run_case(398,'workflows','Switch default address','UPDATE addresses SET is_default=true WHERE id=-9250061 RETURNING is_default','00000');
-- 399: workflows / Verify switched default
SELECT pg_temp.run_case(399,'workflows','Verify switched default','SELECT count(*)=1 AND min(id)=-9250061 FROM addresses WHERE user_id=-9250001 AND is_default','00000');
-- 400: workflows / Cart price query
SELECT pg_temp.run_case(400,'workflows','Cart price query','SELECT count(*)=1 AND sum(i.quantity*v.selling_price)=200000 FROM cart_items i JOIN product_variants v ON v.id=i.variant_id WHERE i.cart_id=-9250020','00000');
\echo Completed 400 of 500 checks
-- 401: workflows / Increase cart quantity
SELECT pg_temp.run_case(401,'workflows','Increase cart quantity','UPDATE cart_items SET quantity=3 WHERE id=-9250030 RETURNING quantity=3','00000');
-- 402: workflows / Decrease cart quantity
SELECT pg_temp.run_case(402,'workflows','Decrease cart quantity','UPDATE cart_items SET quantity=2 WHERE id=-9250030 RETURNING quantity=2','00000');
-- 403: workflows / Conditional stock reservation
SELECT pg_temp.run_case(403,'workflows','Conditional stock reservation','UPDATE product_variants SET stock_quantity=stock_quantity-3 WHERE id=-9250010 AND stock_quantity>=3 RETURNING stock_quantity=17','00000');
-- 404: workflows / Conditional oversell prevented
SELECT pg_temp.run_case(404,'workflows','Conditional oversell prevented','WITH changed AS(UPDATE product_variants SET stock_quantity=stock_quantity-70 WHERE id=-9250010 AND stock_quantity>=70 RETURNING id) SELECT count(*)=0 FROM changed','00000');
-- 405: workflows / Return reserved stock
SELECT pg_temp.run_case(405,'workflows','Return reserved stock','UPDATE product_variants SET stock_quantity=stock_quantity+3 WHERE id=-9250010 RETURNING stock_quantity=20','00000');
-- 406: workflows / Generated order line total
SELECT pg_temp.run_case(406,'workflows','Generated order line total','SELECT line_total=200000 FROM order_items WHERE id=-9250050','00000');
-- 407: workflows / Change catalog price
SELECT pg_temp.run_case(407,'workflows','Change catalog price','UPDATE product_variants SET selling_price=120000 WHERE id=-9250010 RETURNING selling_price=120000','00000');
-- 408: workflows / Order price snapshot preserved
SELECT pg_temp.run_case(408,'workflows','Order price snapshot preserved','SELECT unit_price=100000 AND line_total=200000 FROM order_items WHERE id=-9250050','00000');
-- 409: workflows / Order arithmetic
SELECT pg_temp.run_case(409,'workflows','Order arithmetic','SELECT total_amount=subtotal-discount_amount+shipping_amount+tax_amount FROM orders WHERE id=-9250040','00000');
-- 410: workflows / Confirm order
SELECT pg_temp.run_case(410,'workflows','Confirm order','UPDATE orders SET status=''CONFIRMED'' WHERE id=-9250040 RETURNING status=''CONFIRMED''','00000');
-- 411: workflows / Mark order paid
SELECT pg_temp.run_case(411,'workflows','Mark order paid','UPDATE orders SET status=''PAID'' WHERE id=-9250040 RETURNING status=''PAID''','00000');
-- 412: workflows / Ship order
SELECT pg_temp.run_case(412,'workflows','Ship order','UPDATE orders SET status=''SHIPPED'' WHERE id=-9250040 RETURNING status=''SHIPPED''','00000');
-- 413: workflows / Complete order
SELECT pg_temp.run_case(413,'workflows','Complete order','UPDATE orders SET status=''COMPLETED'' WHERE id=-9250040 RETURNING status=''COMPLETED''','00000');
-- 414: workflows / Order timestamp trigger
SELECT pg_temp.run_case(414,'workflows','Order timestamp trigger','UPDATE orders SET updated_at=''2000-01-01'' WHERE id=-9250040 RETURNING updated_at>''2000-01-01''::timestamptz','00000');
-- 415: workflows / Guest checkout
SELECT pg_temp.run_case(415,'workflows','Guest checkout','INSERT INTO orders(id,order_number,idempotency_key,session_id,currency_code,subtotal,total_amount,shipping_address_snapshot) OVERRIDING SYSTEM VALUE VALUES(-9250041,''TEST500-GUEST'',''00000000-0000-4000-8000-000000008002'',''00000000-0000-4000-8000-000000005002'',''VND'',120000,120000,''{"country_code":"VN"}'') RETURNING user_id IS NULL AND session_id IS NOT NULL','00000');
-- 416: workflows / Guest order item
SELECT pg_temp.run_case(416,'workflows','Guest order item','INSERT INTO order_items(id,order_id,variant_id,product_name_snapshot,sku_snapshot,size_label_snapshot,colour_name_snapshot,unit_price,quantity) OVERRIDING SYSTEM VALUE VALUES(-9250051,-9250041,-9250010,''Fixture product'',''TEST500-V1'',''Fixture XS'',''Black'',120000,1) RETURNING line_total=120000','00000');
-- 417: workflows / Cancel guest order
SELECT pg_temp.run_case(417,'workflows','Cancel guest order','UPDATE orders SET status=''CANCELLED'' WHERE id=-9250041 RETURNING status=''CANCELLED''','00000');
-- 418: workflows / Add second cart item
SELECT pg_temp.run_case(418,'workflows','Add second cart item','INSERT INTO cart_items(id,cart_id,variant_id,quantity) OVERRIDING SYSTEM VALUE VALUES(-9250032,-9250020,-9250011,1) RETURNING quantity=1','00000');
-- 419: workflows / Remove second cart item
SELECT pg_temp.run_case(419,'workflows','Remove second cart item','DELETE FROM cart_items WHERE id=-9250032 RETURNING true','00000');
-- 420: workflows / Checkout cart
SELECT pg_temp.run_case(420,'workflows','Checkout cart','UPDATE carts SET status=''CHECKED_OUT'' WHERE id=-9250020 RETURNING status=''CHECKED_OUT''','00000');
-- 421: workflows / New active cart after checkout
SELECT pg_temp.run_case(421,'workflows','New active cart after checkout','INSERT INTO carts(id,user_id) OVERRIDING SYSTEM VALUE VALUES(-9250023,-9250001) RETURNING status=''ACTIVE''','00000');
-- 422: workflows / Delete empty replacement cart
SELECT pg_temp.run_case(422,'workflows','Delete empty replacement cart','DELETE FROM carts WHERE id=-9250023 RETURNING true','00000');
-- 423: workflows / Reactivate original fixture cart
SELECT pg_temp.run_case(423,'workflows','Reactivate original fixture cart','UPDATE carts SET status=''ACTIVE'' WHERE id=-9250020 RETURNING status=''ACTIVE''','00000');
-- 424: workflows / Add anonymous cart item
SELECT pg_temp.run_case(424,'workflows','Add anonymous cart item','INSERT INTO cart_items(id,cart_id,variant_id,quantity) OVERRIDING SYSTEM VALUE VALUES(-9250033,-9250021,-9250011,1) RETURNING quantity=1','00000');
-- 425: workflows / Delete anonymous cart
SELECT pg_temp.run_case(425,'workflows','Delete anonymous cart','DELETE FROM carts WHERE id=-9250021 RETURNING true','00000');
-- 426: workflows / Cart item cascade
SELECT pg_temp.run_case(426,'workflows','Cart item cascade','SELECT NOT EXISTS(SELECT 1 FROM cart_items WHERE cart_id=-9250021)','00000');
-- 427: workflows / Recommendation ordering
SELECT pg_temp.run_case(427,'workflows','Recommendation ordering','SELECT array_agg(rank ORDER BY rank)=ARRAY[1,2] FROM recommendation_items WHERE request_id=''00000000-0000-4000-8000-000000006001''','00000');
-- 428: workflows / Update recommendation score
SELECT pg_temp.run_case(428,'workflows','Update recommendation score','UPDATE recommendation_items SET score=0.95 WHERE request_id=''00000000-0000-4000-8000-000000006001'' AND rank=1 RETURNING score=0.95','00000');
-- 429: workflows / Fallback tracking
SELECT pg_temp.run_case(429,'workflows','Fallback tracking','UPDATE recommendation_requests SET used_fallback=true WHERE id=''00000000-0000-4000-8000-000000006001'' RETURNING used_fallback','00000');
-- 430: workflows / Latency tracking
SELECT pg_temp.run_case(430,'workflows','Latency tracking','UPDATE recommendation_requests SET latency_ms=12 WHERE id=''00000000-0000-4000-8000-000000006001'' RETURNING latency_ms=12','00000');
-- 431: workflows / Click event
SELECT pg_temp.run_case(431,'workflows','Click event','INSERT INTO interaction_events(id,user_id,product_id,event_type,occurred_at) VALUES(''00000000-0000-4000-8000-000000007002'',-9250001,(SELECT id FROM sample_products WHERE n=1),''CLICK'',CURRENT_TIMESTAMP) RETURNING event_type=''CLICK''','00000');
-- 432: workflows / Dwell event
SELECT pg_temp.run_case(432,'workflows','Dwell event','INSERT INTO interaction_events(id,user_id,product_id,event_type,dwell_time_ms,occurred_at) VALUES(''00000000-0000-4000-8000-000000007003'',-9250001,(SELECT id FROM sample_products WHERE n=1),''VIEW'',1500,CURRENT_TIMESTAMP) RETURNING dwell_time_ms=1500','00000');
-- 433: workflows / Recommendation event attribution
SELECT pg_temp.run_case(433,'workflows','Recommendation event attribution','SELECT e.recommendation_request_id=r.id FROM interaction_events e JOIN recommendation_requests r ON r.id=e.recommendation_request_id WHERE e.id=''00000000-0000-4000-8000-000000007001''','00000');
-- 434: workflows / Cart event quantity
SELECT pg_temp.run_case(434,'workflows','Cart event quantity','INSERT INTO interaction_events(id,user_id,product_id,event_type,quantity,occurred_at) VALUES(''00000000-0000-4000-8000-000000007004'',-9250001,(SELECT id FROM sample_products WHERE n=1),''ADD_CART'',2,CURRENT_TIMESTAMP) RETURNING quantity=2','00000');
-- 435: workflows / Favorite product availability
SELECT pg_temp.run_case(435,'workflows','Favorite product availability','SELECT count(*)>=1 AND bool_and(p.status=''ACTIVE'') FROM favorites f JOIN products p ON p.id=f.product_id WHERE f.user_id=-9250001','00000');
-- 436: workflows / Recommendation product resolution
SELECT pg_temp.run_case(436,'workflows','Recommendation product resolution','SELECT count(*)=2 AND bool_and(p.status=''ACTIVE'') FROM recommendation_items i JOIN products p ON p.id=i.product_id WHERE i.request_id=''00000000-0000-4000-8000-000000006001''','00000');
-- 437: workflows / Session last seen
SELECT pg_temp.run_case(437,'workflows','Session last seen','UPDATE user_sessions SET last_seen_at=clock_timestamp() WHERE id=''00000000-0000-4000-8000-000000005001'' RETURNING last_seen_at>=created_at','00000');
-- 438: workflows / Address ownership
SELECT pg_temp.run_case(438,'workflows','Address ownership','SELECT count(*)=2 AND bool_and(country_code=''VN'') FROM addresses WHERE user_id=-9250001','00000');
-- 439: workflows / Restore fixture catalog price
SELECT pg_temp.run_case(439,'workflows','Restore fixture catalog price','UPDATE product_variants SET selling_price=100000 WHERE id=-9250010 RETURNING selling_price=100000','00000');
-- 440: workflows / Workflow stock and snapshot consistency
SELECT pg_temp.run_case(440,'workflows','Workflow stock and snapshot consistency','SELECT (SELECT stock_quantity FROM product_variants WHERE id=-9250010)=20 AND (SELECT unit_price FROM order_items WHERE id=-9250051)=120000','00000');
-- 441: constraint_rejection / Blank product type
SELECT pg_temp.run_case(441,'constraint_rejection','Blank product type','UPDATE product_types SET name='''' WHERE id=(SELECT product_type_id FROM sample_products WHERE n=1)','23514');
-- 442: constraint_rejection / Duplicate product type code
SELECT pg_temp.run_case(442,'constraint_rejection','Duplicate product type code','INSERT INTO product_types(id,source_code,name,group_name) OVERRIDING SYSTEM VALUE SELECT -9250100,source_code,''Fixture'',''Fixture'' FROM product_types WHERE id=(SELECT product_type_id FROM sample_products WHERE n=1)','23505');
-- 443: constraint_rejection / Blank colour name
SELECT pg_temp.run_case(443,'constraint_rejection','Blank colour name','UPDATE colours SET name='''' WHERE id=(SELECT colour_id FROM sample_products WHERE n=1)','23514');
-- 444: constraint_rejection / Duplicate colour code
SELECT pg_temp.run_case(444,'constraint_rejection','Duplicate colour code','INSERT INTO colours(id,source_code,name) OVERRIDING SYSTEM VALUE SELECT -9250101,source_code,''Fixture'' FROM colours WHERE id=(SELECT colour_id FROM sample_products WHERE n=1)','23505');
-- 445: constraint_rejection / Malformed article ID
SELECT pg_temp.run_case(445,'constraint_rejection','Malformed article ID','UPDATE products SET article_id=''invalid'' WHERE id=(SELECT id FROM sample_products WHERE n=1)','23514');
-- 446: constraint_rejection / Malformed product code
SELECT pg_temp.run_case(446,'constraint_rejection','Malformed product code','UPDATE products SET product_code=''x'' WHERE id=(SELECT id FROM sample_products WHERE n=1)','23514');
-- 447: constraint_rejection / Blank product name
SELECT pg_temp.run_case(447,'constraint_rejection','Blank product name','UPDATE products SET name='''' WHERE id=(SELECT id FROM sample_products WHERE n=1)','23514');
-- 448: constraint_rejection / Missing product type
SELECT pg_temp.run_case(448,'constraint_rejection','Missing product type','UPDATE products SET product_type_id=-999999999 WHERE id=(SELECT id FROM sample_products WHERE n=1)','23503');
-- 449: constraint_rejection / Missing colour
SELECT pg_temp.run_case(449,'constraint_rejection','Missing colour','UPDATE products SET colour_id=-999999999 WHERE id=(SELECT id FROM sample_products WHERE n=1)','23503');
-- 450: constraint_rejection / Invalid product status
SELECT pg_temp.run_case(450,'constraint_rejection','Invalid product status','UPDATE products SET status=''WRONG'' WHERE id=(SELECT id FROM sample_products WHERE n=1)','23514');
\echo Completed 450 of 500 checks
-- 451: constraint_rejection / Duplicate source article
SELECT pg_temp.run_case(451,'constraint_rejection','Duplicate source article','UPDATE products SET article_id=(SELECT article_id FROM sample_products WHERE n=1) WHERE id=(SELECT id FROM sample_products WHERE n=2)','23505');
-- 452: constraint_rejection / Negative stock
SELECT pg_temp.run_case(452,'constraint_rejection','Negative stock','UPDATE product_variants SET stock_quantity=-1 WHERE id=-9250010','23514');
-- 453: constraint_rejection / Malformed currency
SELECT pg_temp.run_case(453,'constraint_rejection','Malformed currency','UPDATE product_variants SET currency_code=''vn'' WHERE id=-9250010','23514');
-- 454: constraint_rejection / Negative selling price
SELECT pg_temp.run_case(454,'constraint_rejection','Negative selling price','UPDATE product_variants SET selling_price=-1 WHERE id=-9250010','23514');
-- 455: constraint_rejection / NaN selling price
SELECT pg_temp.run_case(455,'constraint_rejection','NaN selling price','UPDATE product_variants SET selling_price=''NaN'' WHERE id=-9250010','23514');
-- 456: constraint_rejection / Blank SKU
SELECT pg_temp.run_case(456,'constraint_rejection','Blank SKU','UPDATE product_variants SET sku='''' WHERE id=-9250010','23514');
-- 457: constraint_rejection / Variant missing product
SELECT pg_temp.run_case(457,'constraint_rejection','Variant missing product','UPDATE product_variants SET product_id=-999999999 WHERE id=-9250010','23503');
-- 458: constraint_rejection / Variant missing size
SELECT pg_temp.run_case(458,'constraint_rejection','Variant missing size','UPDATE product_variants SET size_id=-999999999 WHERE id=-9250010','23503');
-- 459: constraint_rejection / Duplicate SKU
SELECT pg_temp.run_case(459,'constraint_rejection','Duplicate SKU','UPDATE product_variants SET sku=''TEST500-V1'' WHERE id=-9250011','23505');
-- 460: constraint_rejection / Duplicate product size
SELECT pg_temp.run_case(460,'constraint_rejection','Duplicate product size','UPDATE product_variants SET size_id=-9250070 WHERE id=-9250011','23505');
-- 461: constraint_rejection / Blank size code
SELECT pg_temp.run_case(461,'constraint_rejection','Blank size code','UPDATE sizes SET code='''' WHERE id=-9250070','23514');
-- 462: constraint_rejection / Blank size label
SELECT pg_temp.run_case(462,'constraint_rejection','Blank size label','UPDATE sizes SET label='''' WHERE id=-9250070','23514');
-- 463: constraint_rejection / Duplicate size code
SELECT pg_temp.run_case(463,'constraint_rejection','Duplicate size code','UPDATE sizes SET code=''__TEST500_XS__'' WHERE id=-9250071','23505');
-- 464: constraint_rejection / Negative image display order
SELECT pg_temp.run_case(464,'constraint_rejection','Negative image display order','UPDATE product_images SET display_order=-1 WHERE product_id=(SELECT id FROM sample_products WHERE n=1)','23514');
-- 465: constraint_rejection / Blank image path
SELECT pg_temp.run_case(465,'constraint_rejection','Blank image path','UPDATE product_images SET image_path='''' WHERE product_id=(SELECT id FROM sample_products WHERE n=1)','23514');
-- 466: constraint_rejection / Image missing product
SELECT pg_temp.run_case(466,'constraint_rejection','Image missing product','UPDATE product_images SET product_id=-999999999 WHERE product_id=(SELECT id FROM sample_products WHERE n=1)','23503');
-- 467: constraint_rejection / Unnormalized account email
SELECT pg_temp.run_case(467,'constraint_rejection','Unnormalized account email','UPDATE users SET email=''UPPER@example.invalid'' WHERE id=-9250001','23514');
-- 468: constraint_rejection / Blank password hash
SELECT pg_temp.run_case(468,'constraint_rejection','Blank password hash','UPDATE users SET password_hash='''' WHERE id=-9250001','23514');
-- 469: constraint_rejection / Invalid account role
SELECT pg_temp.run_case(469,'constraint_rejection','Invalid account role','UPDATE users SET role=''WRONG'' WHERE id=-9250001','23514');
-- 470: constraint_rejection / Invalid account status
SELECT pg_temp.run_case(470,'constraint_rejection','Invalid account status','UPDATE users SET status=''WRONG'' WHERE id=-9250001','23514');
-- 471: constraint_rejection / Duplicate email
SELECT pg_temp.run_case(471,'constraint_rejection','Duplicate email','UPDATE users SET email=''test500-one@example.invalid'' WHERE id=-9250002','23505');
-- 472: constraint_rejection / Expired at creation session
SELECT pg_temp.run_case(472,'constraint_rejection','Expired at creation session','UPDATE user_sessions SET expires_at=created_at WHERE id=''00000000-0000-4000-8000-000000005001''','23514');
-- 473: constraint_rejection / Session missing user
SELECT pg_temp.run_case(473,'constraint_rejection','Session missing user','UPDATE user_sessions SET user_id=-999999999 WHERE id=''00000000-0000-4000-8000-000000005001''','23503');
-- 474: constraint_rejection / Malformed address country
SELECT pg_temp.run_case(474,'constraint_rejection','Malformed address country','UPDATE addresses SET country_code=''vn'' WHERE id=-9250060','23514');
-- 475: constraint_rejection / Two default addresses
SELECT pg_temp.run_case(475,'constraint_rejection','Two default addresses','UPDATE addresses SET is_default=true WHERE id=-9250060','23505');
-- 476: constraint_rejection / Address missing user
SELECT pg_temp.run_case(476,'constraint_rejection','Address missing user','UPDATE addresses SET user_id=-999999999 WHERE id=-9250060','23503');
-- 477: constraint_rejection / Cart without owner
SELECT pg_temp.run_case(477,'constraint_rejection','Cart without owner','UPDATE carts SET user_id=NULL,session_id=NULL WHERE id=-9250020','23514');
-- 478: constraint_rejection / Cart with both owners
SELECT pg_temp.run_case(478,'constraint_rejection','Cart with both owners','UPDATE carts SET session_id=''00000000-0000-4000-8000-000000005002'' WHERE id=-9250020','23514');
-- 479: constraint_rejection / Invalid cart status
SELECT pg_temp.run_case(479,'constraint_rejection','Invalid cart status','UPDATE carts SET status=''WRONG'' WHERE id=-9250020','23514');
-- 480: constraint_rejection / Two active carts
SELECT pg_temp.run_case(480,'constraint_rejection','Two active carts','INSERT INTO carts(id,user_id) OVERRIDING SYSTEM VALUE VALUES(-9250102,-9250001)','23505');
-- 481: constraint_rejection / Zero cart quantity
SELECT pg_temp.run_case(481,'constraint_rejection','Zero cart quantity','UPDATE cart_items SET quantity=0 WHERE id=-9250030','23514');
-- 482: constraint_rejection / Negative cart quantity
SELECT pg_temp.run_case(482,'constraint_rejection','Negative cart quantity','UPDATE cart_items SET quantity=-1 WHERE id=-9250030','23514');
-- 483: constraint_rejection / Cart item missing variant
SELECT pg_temp.run_case(483,'constraint_rejection','Cart item missing variant','UPDATE cart_items SET variant_id=-999999999 WHERE id=-9250030','23503');
-- 484: constraint_rejection / Duplicate cart variant
SELECT pg_temp.run_case(484,'constraint_rejection','Duplicate cart variant','INSERT INTO cart_items(id,cart_id,variant_id,quantity) OVERRIDING SYSTEM VALUE VALUES(-9250103,-9250020,-9250010,1)','23505');
-- 485: constraint_rejection / Wrong order total
SELECT pg_temp.run_case(485,'constraint_rejection','Wrong order total','UPDATE orders SET total_amount=1 WHERE id=-9250040','23514');
-- 486: constraint_rejection / Excessive order discount
SELECT pg_temp.run_case(486,'constraint_rejection','Excessive order discount','UPDATE orders SET discount_amount=400000 WHERE id=-9250040','23514');
-- 487: constraint_rejection / Order without actor
SELECT pg_temp.run_case(487,'constraint_rejection','Order without actor','UPDATE orders SET user_id=NULL,session_id=NULL WHERE id=-9250040','23514');
-- 488: constraint_rejection / Invalid order status
SELECT pg_temp.run_case(488,'constraint_rejection','Invalid order status','UPDATE orders SET status=''WRONG'' WHERE id=-9250040','23514');
-- 489: constraint_rejection / Address snapshot must be object
SELECT pg_temp.run_case(489,'constraint_rejection','Address snapshot must be object','UPDATE orders SET shipping_address_snapshot=''[]'' WHERE id=-9250040','23514');
-- 490: constraint_rejection / Duplicate checkout key
SELECT pg_temp.run_case(490,'constraint_rejection','Duplicate checkout key','UPDATE orders SET idempotency_key=''00000000-0000-4000-8000-000000008001'' WHERE id=-9250041','23505');
-- 491: constraint_rejection / Negative purchased price
SELECT pg_temp.run_case(491,'constraint_rejection','Negative purchased price','UPDATE order_items SET unit_price=-1 WHERE id=-9250050','23514');
-- 492: constraint_rejection / Zero purchased quantity
SELECT pg_temp.run_case(492,'constraint_rejection','Zero purchased quantity','UPDATE order_items SET quantity=0 WHERE id=-9250050','23514');
-- 493: constraint_rejection / Order item missing variant
SELECT pg_temp.run_case(493,'constraint_rejection','Order item missing variant','UPDATE order_items SET variant_id=-999999999 WHERE id=-9250050','23503');
-- 494: constraint_rejection / Zero recommendation limit
SELECT pg_temp.run_case(494,'constraint_rejection','Zero recommendation limit','UPDATE recommendation_requests SET requested_limit=0 WHERE id=''00000000-0000-4000-8000-000000006001''','23514');
-- 495: constraint_rejection / Invalid recommendation placement
SELECT pg_temp.run_case(495,'constraint_rejection','Invalid recommendation placement','UPDATE recommendation_requests SET placement=''WRONG'' WHERE id=''00000000-0000-4000-8000-000000006001''','23514');
-- 496: constraint_rejection / Negative recommendation latency
SELECT pg_temp.run_case(496,'constraint_rejection','Negative recommendation latency','UPDATE recommendation_requests SET latency_ms=-1 WHERE id=''00000000-0000-4000-8000-000000006001''','23514');
-- 497: constraint_rejection / Zero recommendation rank
SELECT pg_temp.run_case(497,'constraint_rejection','Zero recommendation rank','UPDATE recommendation_items SET rank=0 WHERE request_id=''00000000-0000-4000-8000-000000006001'' AND rank=1','23514');
-- 498: constraint_rejection / Duplicate recommendation rank
SELECT pg_temp.run_case(498,'constraint_rejection','Duplicate recommendation rank','UPDATE recommendation_items SET rank=1 WHERE request_id=''00000000-0000-4000-8000-000000006001'' AND rank=2','23505');
-- 499: constraint_rejection / NaN recommendation score
SELECT pg_temp.run_case(499,'constraint_rejection','NaN recommendation score','UPDATE recommendation_items SET score=''NaN'' WHERE request_id=''00000000-0000-4000-8000-000000006001'' AND rank=1','23514');
-- 500: constraint_rejection / Duplicate event ID
SELECT pg_temp.run_case(500,'constraint_rejection','Duplicate event ID','INSERT INTO interaction_events(id,user_id,product_id,event_type,occurred_at) VALUES(''00000000-0000-4000-8000-000000007001'',-9250001,(SELECT id FROM sample_products WHERE n=1),''VIEW'',CURRENT_TIMESTAMP)','23505');
\echo Completed 500 of 500 checks
\o
\copy (SELECT * FROM pg_temp.test_results ORDER BY test_id) TO '/home/baolg/Projects/OOP_Project.2026.1.Group3/database/test-results/queries-500-results.csv' WITH (FORMAT csv,HEADER true)
SELECT json_build_object('executed',count(*),'passed',count(*) FILTER(WHERE passed),'failed',count(*) FILTER(WHERE NOT passed),'expected_rejections',count(*) FILTER(WHERE expected_sqlstate<>'00000' AND passed)) FROM test_results;
ROLLBACK;

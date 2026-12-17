#!/usr/bin/env python3
"""Run 500 PostgreSQL checks using psql and the Python standard library only.

All writes use explicit negative fixture IDs inside a transaction that is rolled
back. Identity sequences are not used. Results distinguish expected constraint
rejections from unexpected SQL errors and assertion failures.
"""
import argparse
import csv
import datetime
import json
import pathlib
import subprocess
import time
from collections import Counter


def quote(value):
    return "'" + str(value).replace("'", "''") + "'"


def build_cases():
    cases = []

    def add(group, name, sql, expected="00000"):
        cases.append(dict(id=len(cases)+1, group=group, name=name, sql=sql, expected=expected))

    tables = "addresses cart_items carts colours dataset_customers favorites historical_purchases import_batches interaction_events order_items orders product_images product_types product_variants products recommendation_items recommendation_requests sizes staging_articles staging_customers staging_transactions user_sessions users".split()
    for table in tables:
        add("schema_integrity", f"Table exists: {table}", f"SELECT to_regclass('public.{table}') IS NOT NULL")
    invariants = [
        ("Product count", "(SELECT count(*) FROM products)=105100"),
        ("Historical customer count", "(SELECT count(*) FROM dataset_customers)=1371980"),
        ("Historical purchase count", "(SELECT count(*) FROM historical_purchases)=31788324"),
        ("Variant count", "(SELECT count(*) FROM product_variants)=642568"),
        ("Size count", "(SELECT count(*) FROM sizes)=70"),
        ("Image count", "(SELECT count(*) FROM product_images)=105100"),
        ("Every product has an image", "NOT EXISTS(SELECT 1 FROM products p WHERE NOT EXISTS(SELECT 1 FROM product_images i WHERE i.product_id=p.id))"),
        ("All catalog products active", "NOT EXISTS(SELECT 1 FROM products WHERE status<>'ACTIVE')"),
        ("Every product has available stock", "NOT EXISTS(SELECT 1 FROM products p WHERE NOT EXISTS(SELECT 1 FROM product_variants v WHERE v.product_id=p.id AND v.is_active AND v.stock_quantity>0))"),
        ("Variant stock and activation", "NOT EXISTS(SELECT 1 FROM product_variants WHERE stock_quantity NOT BETWEEN 0 AND 50 OR NOT is_active)"),
        ("Mock VND price bounds", "NOT EXISTS(SELECT 1 FROM product_variants WHERE selling_price NOT BETWEEN 59000 AND 849000 OR currency_code<>'VND')"),
        ("Consistent price across sizes", "NOT EXISTS(SELECT product_id FROM product_variants GROUP BY product_id HAVING count(DISTINCT selling_price)>1)"),
        ("Source article IDs preserve zeros", "NOT EXISTS(SELECT 1 FROM products WHERE article_id !~ '^0[0-9]{9}$')"),
        ("Detached history retained", "(SELECT count(*) FROM historical_purchases WHERE product_id IS NULL AND source_article_id IS NOT NULL)=136646"),
        ("Historical article reference present", "NOT EXISTS(SELECT 1 FROM historical_purchases WHERE product_id IS NULL AND source_article_id IS NULL)"),
        ("Historical prices finite and nonnegative", "NOT EXISTS(SELECT 1 FROM historical_purchases WHERE source_price<0 OR source_price IN ('NaN'::numeric,'Infinity'::numeric))"),
        ("Historical date bounds", "(SELECT min(purchased_on)=DATE '2018-09-20' AND max(purchased_on)=DATE '2020-09-22' FROM historical_purchases)"),
        ("Raw article count preserved", "(SELECT count(*) FROM staging_articles)=105542"),
        ("Raw customer count preserved", "(SELECT count(*) FROM staging_customers)=1371980"),
        ("Raw purchase count preserved", "(SELECT count(*) FROM staging_transactions)=31788324"),
        ("Four completed source imports", "(SELECT count(*) FROM import_batches)=4"),
        ("All constraints validated", "NOT EXISTS(SELECT 1 FROM pg_constraint WHERE connamespace='public'::regnamespace AND NOT convalidated)"),
        ("All indexes valid", "NOT EXISTS(SELECT 1 FROM pg_index i JOIN pg_class t ON t.oid=i.indrelid WHERE t.relnamespace='public'::regnamespace AND NOT i.indisvalid)"),
        ("Application tables have primary keys", "NOT EXISTS(SELECT 1 FROM pg_class t WHERE t.relnamespace='public'::regnamespace AND t.relkind='r' AND t.relname NOT LIKE 'staging_%' AND NOT EXISTS(SELECT 1 FROM pg_constraint c WHERE c.conrelid=t.oid AND c.contype='p'))"),
        ("Historical foreign keys installed", "(SELECT count(*) FROM pg_constraint WHERE conrelid='historical_purchases'::regclass AND contype='f')=3"),
        ("Product type lookup count", "(SELECT count(*) FROM product_types)=132"),
        ("Colour lookup count", "(SELECT count(*) FROM colours)=50"),
    ]
    for name, expression in invariants:
        add("schema_integrity", name, "SELECT " + expression)
    assert len(cases) == 50

    for n in range(1, 41):
        add("catalog", f"Article lookup {n}", f"SELECT count(*)=1 AND bool_and(p.name<>'' AND p.status='ACTIVE') FROM products p JOIN sample_products s ON s.article_id=p.article_id JOIN product_types t ON t.id=p.product_type_id JOIN colours c ON c.id=p.colour_id WHERE s.n={n}")
    for n in range(1, 21):
        add("catalog", f"Category page {n}", f"WITH page AS(SELECT p.id,p.product_type_id FROM products p WHERE p.product_type_id=(SELECT product_type_id FROM sample_products WHERE n={n}) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(product_type_id=(SELECT product_type_id FROM sample_products WHERE n={n})) FROM page")
        add("catalog", f"Colour page {n}", f"WITH page AS(SELECT p.id,p.colour_id FROM products p WHERE p.colour_id=(SELECT colour_id FROM sample_products WHERE n={n}) ORDER BY p.id LIMIT 25) SELECT count(*)>0 AND bool_and(colour_id=(SELECT colour_id FROM sample_products WHERE n={n})) FROM page")
        add("catalog", f"Name search {n}", f"WITH term AS(SELECT split_part(lower(name),' ',1) AS word FROM sample_products WHERE n={n}), page AS(SELECT p.name FROM products p,term t WHERE p.name ILIKE '%'||t.word||'%' ORDER BY p.id LIMIT 20) SELECT count(*)>0 AND bool_and(position((SELECT word FROM term) IN lower(name))>0) FROM page")
    assert len(cases) == 150

    for n in range(1, 41):
        add("inventory", f"Size options {n}", f"SELECT count(*)>=1 AND bool_and(s.label<>'' AND v.stock_quantity>=0 AND v.currency_code='VND') FROM product_variants v JOIN sizes s ON s.id=v.size_id WHERE v.product_id=(SELECT id FROM sample_products WHERE n={n})")
    for n in range(1, 21):
        add("inventory", f"Unique SKU lookup {n}", f"WITH chosen AS(SELECT sku FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n={n}) ORDER BY id LIMIT 1) SELECT count(*)=1 FROM product_variants WHERE sku=(SELECT sku FROM chosen)")
        add("inventory", f"Available size page {n}", f"SELECT count(*)>0 AND bool_and(stock_quantity>0 AND is_active) FROM(SELECT stock_quantity,is_active FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n={n}) AND is_active AND stock_quantity>0 ORDER BY id LIMIT 20) q")
        add("inventory", f"Price sorting {n}", f"WITH page AS(SELECT selling_price,lag(selling_price) OVER(ORDER BY selling_price,id) AS previous FROM product_variants WHERE product_id=(SELECT id FROM sample_products WHERE n={n}) ORDER BY selling_price,id LIMIT 20) SELECT count(*)>0 AND bool_and(previous IS NULL OR selling_price>=previous) FROM page")
    assert len(cases) == 250

    for n in range(1, 41):
        add("history", f"Customer purchase timeline {n}", f"WITH page AS(SELECT h.*,lag(purchased_on) OVER(ORDER BY purchased_on DESC,id DESC) AS previous FROM historical_purchases h WHERE dataset_customer_id=(SELECT id FROM sample_customers WHERE n={n}) ORDER BY purchased_on DESC,id DESC LIMIT 20) SELECT count(*)>0 AND bool_and(source_price>=0 AND (previous IS NULL OR purchased_on<=previous)) FROM page")
        add("history", f"Article purchase history {n}", f"SELECT count(*)>0 AND bool_and(h.source_price>=0 AND h.sales_channel_id IN(1,2) AND p.article_id ~ '^[0-9]{{10}}$') FROM(SELECT * FROM historical_purchases WHERE product_id=(SELECT id FROM sample_history_products WHERE n={n}) ORDER BY purchased_on DESC LIMIT 20) h JOIN products p ON p.id=h.product_id")
    for n in range(1, 21):
        add("history", f"Removed article history {n}", f"SELECT count(*)>0 AND bool_and(h.source_article_id=(SELECT article_id FROM sample_removed WHERE n={n}) AND h.source_price>=0) FROM(SELECT source_article_id,source_price FROM historical_purchases WHERE product_id IS NULL AND source_article_id=(SELECT article_id FROM sample_removed WHERE n={n}) LIMIT 20) h")
    assert len(cases) == 350

    for n in range(12):
        add("analytics", f"Monthly sales report {n+1}", f"WITH bounds AS(SELECT (DATE '2018-10-01'+make_interval(months=>{n}))::date AS first_day), daily AS(SELECT h.purchased_on,count(*) AS sales,sum(source_price) AS source_total FROM historical_purchases h,bounds b WHERE h.purchased_on>=b.first_day AND h.purchased_on<b.first_day+interval '1 month' GROUP BY h.purchased_on) SELECT count(*) BETWEEN 28 AND 31 AND bool_and(sales>0 AND source_total>=0) FROM daily")
    for n in range(1, 11):
        add("analytics", f"Category inventory value {n}", f"SELECT count(*)>0 AND sum(v.stock_quantity::numeric*v.selling_price)>=0 AND min(v.selling_price)<=avg(v.selling_price) AND avg(v.selling_price)<=max(v.selling_price) FROM product_variants v JOIN products p ON p.id=v.product_id WHERE p.product_type_id=(SELECT id FROM product_types ORDER BY id LIMIT 1 OFFSET {n-1})")
    for n in range(8):
        add("analytics", f"Weekly channel report {n+1}", f"WITH grouped AS(SELECT sales_channel_id,count(*) AS purchases FROM historical_purchases WHERE purchased_on>=DATE '2019-09-01'+{n*7} AND purchased_on<DATE '2019-09-01'+{n*7+7} GROUP BY sales_channel_id) SELECT count(*)=2 AND bool_and(purchases>0 AND sales_channel_id IN(1,2)) FROM grouped")
    assert len(cases) == 380

    u, u2, v, v2, cart, order = -9250001, -9250002, -9250010, -9250011, -9250020, -9250040
    sid, anon, rid, eid = [f"00000000-0000-4000-8000-{n:012d}" for n in (5001,5002,6001,7001)]
    p = "(SELECT id FROM sample_products WHERE n=1)"
    p2 = "(SELECT id FROM sample_products WHERE n=2)"
    workflows = [
        ("Normalized email lookup", f"SELECT count(*)=1 FROM users WHERE email='test500-one@example.invalid' AND id={u}"),
        ("Customer role default", f"SELECT role='CUSTOMER' FROM users WHERE id={u}"),
        ("Address listing", f"SELECT count(*)=2 FROM addresses WHERE user_id={u}"),
        ("One default address", f"SELECT count(*)=1 FROM addresses WHERE user_id={u} AND is_default"),
        ("Authenticated session", f"SELECT user_id={u} FROM user_sessions WHERE id='{sid}'"),
        ("Anonymous session", f"SELECT user_id IS NULL FROM user_sessions WHERE id='{anon}'"),
        ("Session expiry", f"SELECT expires_at>created_at FROM user_sessions WHERE id='{sid}'"),
        ("Favorite lookup", f"SELECT EXISTS(SELECT 1 FROM favorites WHERE user_id={u} AND product_id={p})"),
        ("Add favorite", f"INSERT INTO favorites(user_id,product_id) VALUES({u2},{p2}) RETURNING true"),
        ("Remove favorite", f"DELETE FROM favorites WHERE user_id={u2} AND product_id={p2} RETURNING true"),
        ("Create user session", f"INSERT INTO user_sessions(id,user_id,expires_at) VALUES('00000000-0000-4000-8000-000000005003',{u2},CURRENT_TIMESTAMP+interval '1 hour') RETURNING user_id={u2}"),
        ("Update display name", f"UPDATE users SET display_name='Changed fixture' WHERE id={u} RETURNING display_name='Changed fixture'"),
        ("User timestamp trigger", f"UPDATE users SET updated_at='2000-01-01' WHERE id={u} RETURNING updated_at>'2000-01-01'::timestamptz"),
        ("Disable account", f"UPDATE users SET status='DISABLED' WHERE id={u} RETURNING status='DISABLED'"),
        ("Enable account", f"UPDATE users SET status='ACTIVE' WHERE id={u} RETURNING status='ACTIVE'"),
        ("Update address", "UPDATE addresses SET phone='0000000001' WHERE id=-9250060 RETURNING phone='0000000001'"),
        ("Unset default address", "UPDATE addresses SET is_default=false WHERE id=-9250060 RETURNING NOT is_default"),
        ("Switch default address", "UPDATE addresses SET is_default=true WHERE id=-9250061 RETURNING is_default"),
        ("Verify switched default", f"SELECT count(*)=1 AND min(id)=-9250061 FROM addresses WHERE user_id={u} AND is_default"),
        ("Cart price query", f"SELECT count(*)=1 AND sum(i.quantity*v.selling_price)=200000 FROM cart_items i JOIN product_variants v ON v.id=i.variant_id WHERE i.cart_id={cart}"),
        ("Increase cart quantity", "UPDATE cart_items SET quantity=3 WHERE id=-9250030 RETURNING quantity=3"),
        ("Decrease cart quantity", "UPDATE cart_items SET quantity=2 WHERE id=-9250030 RETURNING quantity=2"),
        ("Conditional stock reservation", f"UPDATE product_variants SET stock_quantity=stock_quantity-3 WHERE id={v} AND stock_quantity>=3 RETURNING stock_quantity=17"),
        ("Conditional oversell prevented", f"WITH changed AS(UPDATE product_variants SET stock_quantity=stock_quantity-70 WHERE id={v} AND stock_quantity>=70 RETURNING id) SELECT count(*)=0 FROM changed"),
        ("Return reserved stock", f"UPDATE product_variants SET stock_quantity=stock_quantity+3 WHERE id={v} RETURNING stock_quantity=20"),
        ("Generated order line total", "SELECT line_total=200000 FROM order_items WHERE id=-9250050"),
        ("Change catalog price", f"UPDATE product_variants SET selling_price=120000 WHERE id={v} RETURNING selling_price=120000"),
        ("Order price snapshot preserved", "SELECT unit_price=100000 AND line_total=200000 FROM order_items WHERE id=-9250050"),
        ("Order arithmetic", f"SELECT total_amount=subtotal-discount_amount+shipping_amount+tax_amount FROM orders WHERE id={order}"),
        ("Confirm order", f"UPDATE orders SET status='CONFIRMED' WHERE id={order} RETURNING status='CONFIRMED'"),
        ("Mark order paid", f"UPDATE orders SET status='PAID' WHERE id={order} RETURNING status='PAID'"),
        ("Ship order", f"UPDATE orders SET status='SHIPPED' WHERE id={order} RETURNING status='SHIPPED'"),
        ("Complete order", f"UPDATE orders SET status='COMPLETED' WHERE id={order} RETURNING status='COMPLETED'"),
        ("Order timestamp trigger", f"UPDATE orders SET updated_at='2000-01-01' WHERE id={order} RETURNING updated_at>'2000-01-01'::timestamptz"),
        ("Guest checkout", f"INSERT INTO orders(id,order_number,idempotency_key,session_id,currency_code,subtotal,total_amount,shipping_address_snapshot) OVERRIDING SYSTEM VALUE VALUES(-9250041,'TEST500-GUEST','00000000-0000-4000-8000-000000008002','{anon}','VND',120000,120000,'{{\"country_code\":\"VN\"}}') RETURNING user_id IS NULL AND session_id IS NOT NULL"),
        ("Guest order item", f"INSERT INTO order_items(id,order_id,variant_id,product_name_snapshot,sku_snapshot,size_label_snapshot,colour_name_snapshot,unit_price,quantity) OVERRIDING SYSTEM VALUE VALUES(-9250051,-9250041,{v},'Fixture product','TEST500-V1','Fixture XS','Black',120000,1) RETURNING line_total=120000"),
        ("Cancel guest order", "UPDATE orders SET status='CANCELLED' WHERE id=-9250041 RETURNING status='CANCELLED'"),
        ("Add second cart item", f"INSERT INTO cart_items(id,cart_id,variant_id,quantity) OVERRIDING SYSTEM VALUE VALUES(-9250032,{cart},{v2},1) RETURNING quantity=1"),
        ("Remove second cart item", "DELETE FROM cart_items WHERE id=-9250032 RETURNING true"),
        ("Checkout cart", f"UPDATE carts SET status='CHECKED_OUT' WHERE id={cart} RETURNING status='CHECKED_OUT'"),
        ("New active cart after checkout", f"INSERT INTO carts(id,user_id) OVERRIDING SYSTEM VALUE VALUES(-9250023,{u}) RETURNING status='ACTIVE'"),
        ("Delete empty replacement cart", "DELETE FROM carts WHERE id=-9250023 RETURNING true"),
        ("Reactivate original fixture cart", f"UPDATE carts SET status='ACTIVE' WHERE id={cart} RETURNING status='ACTIVE'"),
        ("Add anonymous cart item", f"INSERT INTO cart_items(id,cart_id,variant_id,quantity) OVERRIDING SYSTEM VALUE VALUES(-9250033,-9250021,{v2},1) RETURNING quantity=1"),
        ("Delete anonymous cart", "DELETE FROM carts WHERE id=-9250021 RETURNING true"),
        ("Cart item cascade", "SELECT NOT EXISTS(SELECT 1 FROM cart_items WHERE cart_id=-9250021)"),
        ("Recommendation ordering", f"SELECT array_agg(rank ORDER BY rank)=ARRAY[1,2] FROM recommendation_items WHERE request_id='{rid}'"),
        ("Update recommendation score", f"UPDATE recommendation_items SET score=0.95 WHERE request_id='{rid}' AND rank=1 RETURNING score=0.95"),
        ("Fallback tracking", f"UPDATE recommendation_requests SET used_fallback=true WHERE id='{rid}' RETURNING used_fallback"),
        ("Latency tracking", f"UPDATE recommendation_requests SET latency_ms=12 WHERE id='{rid}' RETURNING latency_ms=12"),
        ("Click event", f"INSERT INTO interaction_events(id,user_id,product_id,event_type,occurred_at) VALUES('00000000-0000-4000-8000-000000007002',{u},{p},'CLICK',CURRENT_TIMESTAMP) RETURNING event_type='CLICK'"),
        ("Dwell event", f"INSERT INTO interaction_events(id,user_id,product_id,event_type,dwell_time_ms,occurred_at) VALUES('00000000-0000-4000-8000-000000007003',{u},{p},'VIEW',1500,CURRENT_TIMESTAMP) RETURNING dwell_time_ms=1500"),
        ("Recommendation event attribution", f"SELECT e.recommendation_request_id=r.id FROM interaction_events e JOIN recommendation_requests r ON r.id=e.recommendation_request_id WHERE e.id='{eid}'"),
        ("Cart event quantity", f"INSERT INTO interaction_events(id,user_id,product_id,event_type,quantity,occurred_at) VALUES('00000000-0000-4000-8000-000000007004',{u},{p},'ADD_CART',2,CURRENT_TIMESTAMP) RETURNING quantity=2"),
        ("Favorite product availability", f"SELECT count(*)>=1 AND bool_and(p.status='ACTIVE') FROM favorites f JOIN products p ON p.id=f.product_id WHERE f.user_id={u}"),
        ("Recommendation product resolution", f"SELECT count(*)=2 AND bool_and(p.status='ACTIVE') FROM recommendation_items i JOIN products p ON p.id=i.product_id WHERE i.request_id='{rid}'"),
        ("Session last seen", f"UPDATE user_sessions SET last_seen_at=clock_timestamp() WHERE id='{sid}' RETURNING last_seen_at>=created_at"),
        ("Address ownership", f"SELECT count(*)=2 AND bool_and(country_code='VN') FROM addresses WHERE user_id={u}"),
        ("Restore fixture catalog price", f"UPDATE product_variants SET selling_price=100000 WHERE id={v} RETURNING selling_price=100000"),
        ("Workflow stock and snapshot consistency", f"SELECT (SELECT stock_quantity FROM product_variants WHERE id={v})=20 AND (SELECT unit_price FROM order_items WHERE id=-9250051)=120000"),
    ]
    assert len(workflows) == 60, len(workflows)
    for name, sql in workflows:
        add("workflows", name, sql)

    rejects = [
        ("Blank product type", "UPDATE product_types SET name='' WHERE id=(SELECT product_type_id FROM sample_products WHERE n=1)", "23514"),
        ("Duplicate product type code", "INSERT INTO product_types(id,source_code,name,group_name) OVERRIDING SYSTEM VALUE SELECT -9250100,source_code,'Fixture','Fixture' FROM product_types WHERE id=(SELECT product_type_id FROM sample_products WHERE n=1)", "23505"),
        ("Blank colour name", "UPDATE colours SET name='' WHERE id=(SELECT colour_id FROM sample_products WHERE n=1)", "23514"),
        ("Duplicate colour code", "INSERT INTO colours(id,source_code,name) OVERRIDING SYSTEM VALUE SELECT -9250101,source_code,'Fixture' FROM colours WHERE id=(SELECT colour_id FROM sample_products WHERE n=1)", "23505"),
        ("Malformed article ID", f"UPDATE products SET article_id='invalid' WHERE id={p}", "23514"),
        ("Malformed product code", f"UPDATE products SET product_code='x' WHERE id={p}", "23514"),
        ("Blank product name", f"UPDATE products SET name='' WHERE id={p}", "23514"),
        ("Missing product type", f"UPDATE products SET product_type_id=-999999999 WHERE id={p}", "23503"),
        ("Missing colour", f"UPDATE products SET colour_id=-999999999 WHERE id={p}", "23503"),
        ("Invalid product status", f"UPDATE products SET status='WRONG' WHERE id={p}", "23514"),
        ("Duplicate source article", f"UPDATE products SET article_id=(SELECT article_id FROM sample_products WHERE n=1) WHERE id={p2}", "23505"),
        ("Negative stock", f"UPDATE product_variants SET stock_quantity=-1 WHERE id={v}", "23514"),
        ("Malformed currency", f"UPDATE product_variants SET currency_code='vn' WHERE id={v}", "23514"),
        ("Negative selling price", f"UPDATE product_variants SET selling_price=-1 WHERE id={v}", "23514"),
        ("NaN selling price", f"UPDATE product_variants SET selling_price='NaN' WHERE id={v}", "23514"),
        ("Blank SKU", f"UPDATE product_variants SET sku='' WHERE id={v}", "23514"),
        ("Variant missing product", f"UPDATE product_variants SET product_id=-999999999 WHERE id={v}", "23503"),
        ("Variant missing size", f"UPDATE product_variants SET size_id=-999999999 WHERE id={v}", "23503"),
        ("Duplicate SKU", f"UPDATE product_variants SET sku='TEST500-V1' WHERE id={v2}", "23505"),
        ("Duplicate product size", f"UPDATE product_variants SET size_id=-9250070 WHERE id={v2}", "23505"),
        ("Blank size code", "UPDATE sizes SET code='' WHERE id=-9250070", "23514"),
        ("Blank size label", "UPDATE sizes SET label='' WHERE id=-9250070", "23514"),
        ("Duplicate size code", "UPDATE sizes SET code='__TEST500_XS__' WHERE id=-9250071", "23505"),
        ("Negative image display order", f"UPDATE product_images SET display_order=-1 WHERE product_id={p}", "23514"),
        ("Blank image path", f"UPDATE product_images SET image_path='' WHERE product_id={p}", "23514"),
        ("Image missing product", f"UPDATE product_images SET product_id=-999999999 WHERE product_id={p}", "23503"),
        ("Unnormalized account email", f"UPDATE users SET email='UPPER@example.invalid' WHERE id={u}", "23514"),
        ("Blank password hash", f"UPDATE users SET password_hash='' WHERE id={u}", "23514"),
        ("Invalid account role", f"UPDATE users SET role='WRONG' WHERE id={u}", "23514"),
        ("Invalid account status", f"UPDATE users SET status='WRONG' WHERE id={u}", "23514"),
        ("Duplicate email", f"UPDATE users SET email='test500-one@example.invalid' WHERE id={u2}", "23505"),
        ("Expired at creation session", f"UPDATE user_sessions SET expires_at=created_at WHERE id='{sid}'", "23514"),
        ("Session missing user", f"UPDATE user_sessions SET user_id=-999999999 WHERE id='{sid}'", "23503"),
        ("Malformed address country", "UPDATE addresses SET country_code='vn' WHERE id=-9250060", "23514"),
        ("Two default addresses", "UPDATE addresses SET is_default=true WHERE id=-9250060", "23505"),
        ("Address missing user", "UPDATE addresses SET user_id=-999999999 WHERE id=-9250060", "23503"),
        ("Cart without owner", f"UPDATE carts SET user_id=NULL,session_id=NULL WHERE id={cart}", "23514"),
        ("Cart with both owners", f"UPDATE carts SET session_id='{anon}' WHERE id={cart}", "23514"),
        ("Invalid cart status", f"UPDATE carts SET status='WRONG' WHERE id={cart}", "23514"),
        ("Two active carts", f"INSERT INTO carts(id,user_id) OVERRIDING SYSTEM VALUE VALUES(-9250102,{u})", "23505"),
        ("Zero cart quantity", "UPDATE cart_items SET quantity=0 WHERE id=-9250030", "23514"),
        ("Negative cart quantity", "UPDATE cart_items SET quantity=-1 WHERE id=-9250030", "23514"),
        ("Cart item missing variant", "UPDATE cart_items SET variant_id=-999999999 WHERE id=-9250030", "23503"),
        ("Duplicate cart variant", f"INSERT INTO cart_items(id,cart_id,variant_id,quantity) OVERRIDING SYSTEM VALUE VALUES(-9250103,{cart},{v},1)", "23505"),
        ("Wrong order total", f"UPDATE orders SET total_amount=1 WHERE id={order}", "23514"),
        ("Excessive order discount", f"UPDATE orders SET discount_amount=400000 WHERE id={order}", "23514"),
        ("Order without actor", f"UPDATE orders SET user_id=NULL,session_id=NULL WHERE id={order}", "23514"),
        ("Invalid order status", f"UPDATE orders SET status='WRONG' WHERE id={order}", "23514"),
        ("Address snapshot must be object", f"UPDATE orders SET shipping_address_snapshot='[]' WHERE id={order}", "23514"),
        ("Duplicate checkout key", "UPDATE orders SET idempotency_key='00000000-0000-4000-8000-000000008001' WHERE id=-9250041", "23505"),
        ("Negative purchased price", "UPDATE order_items SET unit_price=-1 WHERE id=-9250050", "23514"),
        ("Zero purchased quantity", "UPDATE order_items SET quantity=0 WHERE id=-9250050", "23514"),
        ("Order item missing variant", "UPDATE order_items SET variant_id=-999999999 WHERE id=-9250050", "23503"),
        ("Zero recommendation limit", f"UPDATE recommendation_requests SET requested_limit=0 WHERE id='{rid}'", "23514"),
        ("Invalid recommendation placement", f"UPDATE recommendation_requests SET placement='WRONG' WHERE id='{rid}'", "23514"),
        ("Negative recommendation latency", f"UPDATE recommendation_requests SET latency_ms=-1 WHERE id='{rid}'", "23514"),
        ("Zero recommendation rank", f"UPDATE recommendation_items SET rank=0 WHERE request_id='{rid}' AND rank=1", "23514"),
        ("Duplicate recommendation rank", f"UPDATE recommendation_items SET rank=1 WHERE request_id='{rid}' AND rank=2", "23505"),
        ("NaN recommendation score", f"UPDATE recommendation_items SET score='NaN' WHERE request_id='{rid}' AND rank=1", "23514"),
        ("Duplicate event ID", f"INSERT INTO interaction_events(id,user_id,product_id,event_type,occurred_at) VALUES('{eid}',{u},{p},'VIEW',CURRENT_TIMESTAMP)", "23505"),
    ]
    assert len(rejects) == 60, len(rejects)
    for name, sql, state in rejects:
        add("constraint_rejection", name, sql, state)
    assert len(cases) == 500
    return cases


PREPARE = """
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
"""

FIXTURES = """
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
"""

SNAPSHOT = """SELECT json_build_object(
'variants',(SELECT md5(string_agg(concat_ws(':',id,sku,selling_price,currency_code,stock_quantity,is_active,updated_at),',' ORDER BY id)) FROM public.product_variants),
'products',(SELECT md5(string_agg(concat_ws(':',id,article_id,name,status,updated_at),',' ORDER BY id)) FROM public.products),
'history_count',(SELECT count(*) FROM public.historical_purchases),
'live_counts',(SELECT json_object_agg(table_name,n) FROM(
 SELECT 'users' AS table_name,count(*) AS n FROM public.users UNION ALL SELECT 'orders',count(*) FROM public.orders
 UNION ALL SELECT 'carts',count(*) FROM public.carts UNION ALL SELECT 'cart_items',count(*) FROM public.cart_items
 UNION ALL SELECT 'events',count(*) FROM public.interaction_events UNION ALL SELECT 'sessions',count(*) FROM public.user_sessions
 UNION ALL SELECT 'addresses',count(*) FROM public.addresses UNION ALL SELECT 'order_items',count(*) FROM public.order_items
 UNION ALL SELECT 'recommendations',count(*) FROM public.recommendation_requests UNION ALL SELECT 'favorites',count(*) FROM public.favorites
 UNION ALL SELECT 'sizes',count(*) FROM public.sizes) q),
'sequences',(SELECT json_object_agg(sequencename,last_value) FROM pg_sequences WHERE schemaname='public'))"""


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--database", default="fashion_store")
    parser.add_argument("--output-dir", type=pathlib.Path, default=pathlib.Path(__file__).resolve().parents[1]/"test-results")
    parser.add_argument("--generate-only", action="store_true")
    args = parser.parse_args()
    cases = build_cases()
    output = args.output_dir.resolve()
    output.mkdir(parents=True, exist_ok=True)
    csv_file = output/"queries-500-results.csv"
    sql_file = output/"queries-500.sql"
    progress_file = output/"queries-500-progress.log"
    statements = ["\\set ON_ERROR_STOP on", "\\pset pager off", "\\pset format unaligned", "\\pset tuples_only on", "\\o " + quote(progress_file), PREPARE]
    for case in cases:
        if case["id"] == 381:
            statements.append(FIXTURES)
        statements.append(f"-- {case['id']:03d}: {case['group']} / {case['name']}\nSELECT pg_temp.run_case({case['id']},{quote(case['group'])},{quote(case['name'])},{quote(case['sql'])},{quote(case['expected'])});")
        if case["id"] % 50 == 0:
            statements.append(f"\\echo Completed {case['id']} of 500 checks")
    statements += ["\\o", f"\\copy (SELECT * FROM pg_temp.test_results ORDER BY test_id) TO {quote(csv_file)} WITH (FORMAT csv,HEADER true)",
                   "SELECT json_build_object('executed',count(*),'passed',count(*) FILTER(WHERE passed),'failed',count(*) FILTER(WHERE NOT passed),'expected_rejections',count(*) FILTER(WHERE expected_sqlstate<>'00000' AND passed)) FROM test_results;", "ROLLBACK;"]
    sql_file.write_text("\n".join(statements)+"\n")
    if args.generate_only:
        print(f"Generated exactly {len(cases)} checks: {sql_file}", flush=True)
        return
    base = ["psql","-X","-w","-d",args.database,"-v","ON_ERROR_STOP=1"]

    def snapshot():
        result = subprocess.run(base+["-t","-A","-c",SNAPSHOT], text=True, capture_output=True, check=True)
        return json.loads(result.stdout)

    before = snapshot()
    start = time.perf_counter()
    completed = subprocess.run(base+["-f",str(sql_file)], text=True)
    elapsed = time.perf_counter()-start
    after = snapshot()
    rows = list(csv.DictReader(csv_file.open())) if csv_file.exists() else []
    failed = [row for row in rows if row["passed"] != "t"]
    times = sorted(float(row["elapsed_ms"]) for row in rows)
    report = dict(
        executed_at_utc=datetime.datetime.now(datetime.timezone.utc).isoformat(),
        requested_checks=500, executed_checks=len(rows), passed_checks=len(rows)-len(failed),
        failed_checks=len(failed), unexpected_sql_errors=sum(row["actual_sqlstate"] not in ("00000",row["expected_sqlstate"]) for row in rows),
        expected_rejections=sum(row["expected_sqlstate"]!="00000" and row["passed"]=="t" for row in rows),
        category_counts=dict(Counter(row["category"] for row in rows)),
        elapsed_seconds=round(elapsed,3), total_query_ms=round(sum(times),3),
        median_query_ms=times[len(times)//2] if times else None,
        p95_query_ms=times[max(0,(len(times)*95+99)//100-1)] if times else None,
        slowest_queries=sorted(rows,key=lambda row:float(row["elapsed_ms"]),reverse=True)[:10],
        failures=[dict(row,sql=cases[int(row["test_id"])-1]["sql"]) for row in failed],
        permanent_data_and_sequences_unchanged=(before==after), psql_exit_code=completed.returncode,
        method="500 sequential test statements; setup, logging, control, and rollback statements are additional. Constraint rejections count as passed only for the exact expected SQLSTATE.",
    )
    (output/"queries-500-summary.json").write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps({k:v for k,v in report.items() if k not in {"slowest_queries","failures"}},indent=2),flush=True)
    if completed.returncode or len(rows)!=500 or failed or before!=after:
        raise SystemExit(1)


if __name__ == "__main__":
    main()

-- Run after both migrations and imports. All test rows/updates are rolled back.
-- Identity sequences can advance during tests; gaps are expected and harmless.
\set ON_ERROR_STOP on
\if :{?expected_products}
\else
\set expected_products 105542
\endif
BEGIN;
SET LOCAL search_path = public, pg_catalog;
CREATE TEMP TABLE verification_expectations (product_count bigint) ON COMMIT DROP;
INSERT INTO verification_expectations VALUES (:expected_products);

DO $$
DECLARE
    p_id bigint;
    size_key bigint;
    variant_key bigint;
    user_key bigint;
    session_key uuid;
    cart_key bigint;
    order_key bigint;
    request_key uuid;
    event_key uuid := gen_random_uuid();
BEGIN
    IF EXISTS (SELECT 1 FROM pg_constraint WHERE connamespace='public'::regnamespace AND NOT convalidated) THEN
        RAISE EXCEPTION 'There are unvalidated constraints';
    END IF;
    IF (SELECT count(*) FROM pg_constraint WHERE conrelid='historical_purchases'::regclass AND contype='f') <> 3 THEN
        RAISE EXCEPTION 'V002 historical-purchase foreign keys are missing';
    END IF;
    IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class t ON t.oid=i.indrelid
               WHERE t.relnamespace='public'::regnamespace AND NOT i.indisvalid) THEN
        RAISE EXCEPTION 'There are invalid indexes';
    END IF;
    IF (SELECT count(*) FROM products) <> (SELECT product_count FROM verification_expectations)
       OR (SELECT count(*) FROM dataset_customers) <> 1371980
       OR (SELECT count(*) FROM historical_purchases) <> 31788324 THEN
        RAISE EXCEPTION 'Imported table counts do not match the dataset';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM import_batches WHERE source_key='images')
       OR (SELECT count(*) FROM product_images) <> (SELECT row_count FROM import_batches WHERE source_key='images') THEN
        RAISE EXCEPTION 'Image count differs from the imported manifest';
    END IF;

    SELECT id INTO STRICT p_id FROM products WHERE article_id='0108775015';
    INSERT INTO sizes (code, label) VALUES ('__VERIFY_ONLY__', 'Test size') RETURNING id INTO size_key;
    INSERT INTO product_variants (product_id,size_id,sku,selling_price,currency_code,stock_quantity)
    VALUES (p_id,size_key,'__VERIFY_ONLY__',100,'VND',5) RETURNING id INTO variant_key;

    BEGIN
        UPDATE product_variants SET stock_quantity=-1 WHERE id=variant_key;
        RAISE EXCEPTION 'Negative stock was accepted';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    BEGIN
        UPDATE product_variants SET product_id=-1 WHERE id=variant_key;
        RAISE EXCEPTION 'Missing product reference was accepted';
    EXCEPTION WHEN foreign_key_violation THEN NULL;
    END;
    BEGIN
        INSERT INTO product_variants(product_id,size_id,sku,selling_price,currency_code)
        VALUES(p_id,size_key,'__VERIFY_DUPLICATE__',100,'VND');
        RAISE EXCEPTION 'Duplicate product/size was accepted';
    EXCEPTION WHEN unique_violation THEN NULL;
    END;

    INSERT INTO users(email,password_hash,display_name)
    VALUES ('verify-only@example.invalid','not-a-real-password-hash','Verification only') RETURNING id INTO user_key;
    INSERT INTO user_sessions(user_id,expires_at)
    VALUES(user_key, CURRENT_TIMESTAMP + interval '1 hour') RETURNING id INTO session_key;
    BEGIN
        INSERT INTO carts(user_id,session_id) VALUES(user_key,session_key);
        RAISE EXCEPTION 'Cart with two owners was accepted';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    INSERT INTO carts(user_id) VALUES(user_key) RETURNING id INTO cart_key;
    BEGIN
        INSERT INTO carts(user_id) VALUES(user_key);
        RAISE EXCEPTION 'Duplicate active cart was accepted';
    EXCEPTION WHEN unique_violation THEN NULL;
    END;
    INSERT INTO cart_items(cart_id,variant_id,quantity) VALUES(cart_key,variant_key,2);
    BEGIN
        INSERT INTO cart_items(cart_id,variant_id,quantity) VALUES(cart_key,variant_key,0);
        RAISE EXCEPTION 'Zero cart quantity was accepted';
    EXCEPTION WHEN check_violation THEN NULL;
    END;

    INSERT INTO orders(order_number,idempotency_key,user_id,currency_code,subtotal,total_amount,shipping_address_snapshot)
    VALUES('__VERIFY_ONLY__',gen_random_uuid(),user_key,'VND',200,200,'{"recipient_name":"Verification only","country_code":"VN"}')
    RETURNING id INTO order_key;
    INSERT INTO order_items(order_id,variant_id,product_name_snapshot,sku_snapshot,size_label_snapshot,colour_name_snapshot,unit_price,quantity)
    VALUES(order_key,variant_key,'Original product','__VERIFY_ONLY__','Test size','Black',100,2);
    BEGIN
        UPDATE orders SET total_amount=199 WHERE id=order_key;
        RAISE EXCEPTION 'Incorrect order total was accepted';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    UPDATE product_variants SET selling_price=150 WHERE id=variant_key;
    IF (SELECT unit_price FROM order_items WHERE order_id=order_key) <> 100
       OR (SELECT line_total FROM order_items WHERE order_id=order_key) <> 200 THEN
        RAISE EXCEPTION 'Order price snapshot changed after catalog update';
    END IF;
    UPDATE product_variants SET updated_at='2000-01-01' WHERE id=variant_key;
    IF (SELECT updated_at FROM product_variants WHERE id=variant_key) <= '2000-01-01'::timestamptz THEN
        RAISE EXCEPTION 'updated_at trigger failed';
    END IF;

    INSERT INTO recommendation_requests(user_id,placement,requested_limit,provider_version)
    VALUES(user_key,'HOME',5,'verification-only') RETURNING id INTO request_key;
    INSERT INTO recommendation_items(request_id,rank,product_id) VALUES(request_key,1,p_id);
    INSERT INTO interaction_events(id,user_id,product_id,recommendation_request_id,event_type,occurred_at)
    VALUES(event_key,user_key,p_id,request_key,'CLICK',CURRENT_TIMESTAMP);
    BEGIN
        INSERT INTO interaction_events(id,user_id,product_id,event_type,occurred_at)
        VALUES(event_key,user_key,p_id,'CLICK',CURRENT_TIMESTAMP);
        RAISE EXCEPTION 'Duplicate event ID was accepted';
    EXCEPTION WHEN unique_violation THEN NULL;
    END;
    RAISE NOTICE 'PASS: imports, constraints, ownership, variants, order snapshots, timestamps, and event idempotency.';
END;
$$;
ROLLBACK;

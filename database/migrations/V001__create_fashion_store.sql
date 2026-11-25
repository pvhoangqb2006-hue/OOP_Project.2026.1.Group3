-- PostgreSQL 18. Apply once to a database without the application tables.
-- Raw staging tables are independent and are never changed here.
-- V002 completes the historical-purchase constraints and indexes after bulk loading.
BEGIN;
SET LOCAL search_path = public, pg_catalog;

CREATE TABLE import_batches (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source_key text NOT NULL CHECK (source_key IN ('articles', 'customers', 'transactions', 'images')),
    source_filename text NOT NULL,
    file_checksum varchar(64) NOT NULL CHECK (file_checksum ~ '^[0-9a-f]{64}$'),
    row_count bigint NOT NULL CHECK (row_count >= 0),
    imported_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (source_key, file_checksum)
);

CREATE TABLE product_types (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source_code integer NOT NULL UNIQUE,
    name text NOT NULL CHECK (btrim(name) <> ''),
    group_name text NOT NULL CHECK (btrim(group_name) <> '')
);

CREATE TABLE colours (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source_code integer NOT NULL UNIQUE,
    name text NOT NULL CHECK (btrim(name) <> '')
);

CREATE TABLE products (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    article_id varchar(10) NOT NULL UNIQUE CHECK (article_id ~ '^[0-9]{10}$'),
    product_code varchar(7) NOT NULL CHECK (product_code ~ '^[0-9]{7}$'),
    name text NOT NULL CHECK (btrim(name) <> ''),
    description text,
    product_type_id bigint NOT NULL REFERENCES product_types(id),
    colour_id bigint NOT NULL REFERENCES colours(id),
    status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    import_batch_id bigint REFERENCES import_batches(id),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX products_code_idx ON products(product_code);
CREATE INDEX products_type_idx ON products(product_type_id);
CREATE INDEX products_colour_idx ON products(colour_id);
CREATE INDEX products_import_idx ON products(import_batch_id);

CREATE TABLE sizes (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code text NOT NULL UNIQUE CHECK (btrim(code) <> ''),
    label text NOT NULL CHECK (btrim(label) <> '')
);

CREATE TABLE product_variants (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id bigint NOT NULL REFERENCES products(id),
    size_id bigint NOT NULL REFERENCES sizes(id),
    sku text NOT NULL UNIQUE CHECK (btrim(sku) <> ''),
    selling_price numeric(14,2) NOT NULL CHECK (selling_price >= 0 AND selling_price <> 'NaN'::numeric),
    currency_code varchar(3) NOT NULL CHECK (currency_code ~ '^[A-Z]{3}$'),
    stock_quantity integer NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    is_active boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (product_id, size_id)
);
CREATE INDEX variants_size_idx ON product_variants(size_id);

CREATE TABLE product_images (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id bigint NOT NULL REFERENCES products(id),
    image_path text NOT NULL CHECK (btrim(image_path) <> ''),
    display_order integer NOT NULL DEFAULT 0 CHECK (display_order >= 0),
    UNIQUE (product_id, image_path),
    UNIQUE (product_id, display_order)
);

CREATE TABLE dataset_customers (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source_customer_id varchar(64) NOT NULL UNIQUE CHECK (source_customer_id ~ '^[0-9a-f]{64}$'),
    age smallint CHECK (age BETWEEN 0 AND 130),
    club_member_status text,
    fashion_news_frequency text,
    fn boolean,
    active boolean,
    postal_code_hash varchar(64) CHECK (postal_code_hash ~ '^[0-9a-f]{64}$'),
    import_batch_id bigint NOT NULL REFERENCES import_batches(id)
);
CREATE INDEX dataset_customers_import_idx ON dataset_customers(import_batch_id);

CREATE TABLE historical_purchases (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    dataset_customer_id bigint NOT NULL,
    product_id bigint NOT NULL,
    purchased_on date NOT NULL,
    source_price numeric NOT NULL CHECK (
        source_price >= 0 AND source_price NOT IN ('NaN'::numeric, 'Infinity'::numeric)
    ),
    sales_channel_id smallint NOT NULL CHECK (sales_channel_id IN (1, 2)),
    import_batch_id bigint NOT NULL
);
COMMENT ON TABLE historical_purchases IS
    'Historical H&M rows, preserving repetitions and original decimal prices. V002 installs foreign keys after bulk load.';
COMMENT ON COLUMN historical_purchases.source_price IS
    'Source dataset value; not a store selling price or an established currency amount.';

CREATE TABLE users (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email text NOT NULL UNIQUE CHECK (email = lower(btrim(email)) AND position('@' IN email) > 1),
    password_hash text NOT NULL CHECK (btrim(password_hash) <> ''),
    display_name text NOT NULL CHECK (btrim(display_name) <> ''),
    role varchar(16) NOT NULL DEFAULT 'CUSTOMER' CHECK (role IN ('CUSTOMER', 'ADMIN')),
    status varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE user_sessions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id bigint REFERENCES users(id),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_seen_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NOT NULL,
    CHECK (expires_at > created_at)
);
CREATE INDEX sessions_user_idx ON user_sessions(user_id);
CREATE INDEX sessions_expiry_idx ON user_sessions(expires_at);

CREATE TABLE addresses (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES users(id),
    recipient_name text NOT NULL CHECK (btrim(recipient_name) <> ''),
    phone text NOT NULL CHECK (btrim(phone) <> ''),
    line1 text NOT NULL CHECK (btrim(line1) <> ''),
    line2 text,
    city text NOT NULL CHECK (btrim(city) <> ''),
    region text,
    postal_code text,
    country_code varchar(2) NOT NULL CHECK (country_code ~ '^[A-Z]{2}$'),
    is_default boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX addresses_user_idx ON addresses(user_id);
CREATE UNIQUE INDEX addresses_one_default_idx ON addresses(user_id) WHERE is_default;

CREATE TABLE favorites (
    user_id bigint NOT NULL REFERENCES users(id),
    product_id bigint NOT NULL REFERENCES products(id),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, product_id)
);
CREATE INDEX favorites_product_idx ON favorites(product_id);

CREATE TABLE carts (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint REFERENCES users(id),
    session_id uuid REFERENCES user_sessions(id),
    status varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CHECKED_OUT', 'ABANDONED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (num_nonnulls(user_id, session_id) = 1)
);
CREATE INDEX carts_user_idx ON carts(user_id);
CREATE INDEX carts_session_idx ON carts(session_id);
CREATE UNIQUE INDEX carts_one_active_user_idx ON carts(user_id) WHERE status = 'ACTIVE';
CREATE UNIQUE INDEX carts_one_active_session_idx ON carts(session_id) WHERE status = 'ACTIVE';

CREATE TABLE cart_items (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cart_id bigint NOT NULL REFERENCES carts(id) ON DELETE CASCADE,
    variant_id bigint NOT NULL REFERENCES product_variants(id),
    quantity integer NOT NULL CHECK (quantity > 0),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (cart_id, variant_id)
);
CREATE INDEX cart_items_variant_idx ON cart_items(variant_id);

CREATE TABLE orders (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_number text NOT NULL UNIQUE CHECK (btrim(order_number) <> ''),
    idempotency_key uuid NOT NULL UNIQUE,
    user_id bigint REFERENCES users(id),
    session_id uuid REFERENCES user_sessions(id),
    status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (
        status IN ('PENDING', 'CONFIRMED', 'PAID', 'SHIPPED', 'COMPLETED', 'CANCELLED')
    ),
    currency_code varchar(3) NOT NULL CHECK (currency_code ~ '^[A-Z]{3}$'),
    subtotal numeric(14,2) NOT NULL CHECK (subtotal >= 0 AND subtotal <> 'NaN'::numeric),
    discount_amount numeric(14,2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0 AND discount_amount <> 'NaN'::numeric),
    shipping_amount numeric(14,2) NOT NULL DEFAULT 0 CHECK (shipping_amount >= 0 AND shipping_amount <> 'NaN'::numeric),
    tax_amount numeric(14,2) NOT NULL DEFAULT 0 CHECK (tax_amount >= 0 AND tax_amount <> 'NaN'::numeric),
    total_amount numeric(14,2) NOT NULL CHECK (total_amount >= 0 AND total_amount <> 'NaN'::numeric),
    shipping_address_snapshot jsonb NOT NULL CHECK (jsonb_typeof(shipping_address_snapshot) = 'object'),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (num_nonnulls(user_id, session_id) >= 1),
    CHECK (discount_amount <= subtotal),
    CHECK (total_amount = subtotal - discount_amount + shipping_amount + tax_amount)
);
CREATE INDEX orders_user_date_idx ON orders(user_id, created_at DESC);
CREATE INDEX orders_session_idx ON orders(session_id);

CREATE TABLE order_items (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES orders(id),
    variant_id bigint NOT NULL REFERENCES product_variants(id),
    product_name_snapshot text NOT NULL CHECK (btrim(product_name_snapshot) <> ''),
    sku_snapshot text NOT NULL CHECK (btrim(sku_snapshot) <> ''),
    size_label_snapshot text NOT NULL CHECK (btrim(size_label_snapshot) <> ''),
    colour_name_snapshot text NOT NULL CHECK (btrim(colour_name_snapshot) <> ''),
    unit_price numeric(14,2) NOT NULL CHECK (unit_price >= 0 AND unit_price <> 'NaN'::numeric),
    quantity integer NOT NULL CHECK (quantity > 0),
    line_total numeric(24,2) GENERATED ALWAYS AS (unit_price * quantity) STORED
);
CREATE INDEX order_items_order_idx ON order_items(order_id);
CREATE INDEX order_items_variant_idx ON order_items(variant_id);

CREATE TABLE recommendation_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id bigint REFERENCES users(id),
    session_id uuid REFERENCES user_sessions(id),
    placement varchar(16) NOT NULL CHECK (placement IN ('HOME', 'PRODUCT', 'CART', 'PERSONALIZED')),
    requested_limit integer NOT NULL CHECK (requested_limit BETWEEN 1 AND 1000),
    provider_version text NOT NULL,
    context jsonb NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(context) = 'object'),
    used_fallback boolean NOT NULL DEFAULT false,
    latency_ms integer CHECK (latency_ms >= 0),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (num_nonnulls(user_id, session_id) >= 1)
);
CREATE INDEX recommendation_requests_user_idx ON recommendation_requests(user_id, created_at DESC);
CREATE INDEX recommendation_requests_session_idx ON recommendation_requests(session_id);

CREATE TABLE recommendation_items (
    request_id uuid NOT NULL REFERENCES recommendation_requests(id) ON DELETE CASCADE,
    rank integer NOT NULL CHECK (rank > 0),
    product_id bigint NOT NULL REFERENCES products(id),
    score double precision CHECK (score NOT IN ('NaN'::float8, 'Infinity'::float8, '-Infinity'::float8)),
    reason text,
    PRIMARY KEY (request_id, rank),
    UNIQUE (request_id, product_id)
);
CREATE INDEX recommendation_items_product_idx ON recommendation_items(product_id);

CREATE TABLE interaction_events (
    id uuid PRIMARY KEY,
    user_id bigint REFERENCES users(id),
    session_id uuid REFERENCES user_sessions(id),
    product_id bigint NOT NULL REFERENCES products(id),
    recommendation_request_id uuid REFERENCES recommendation_requests(id),
    event_type varchar(16) NOT NULL CHECK (
        event_type IN ('IMPRESSION', 'CLICK', 'VIEW', 'FAVORITE', 'ADD_CART', 'REMOVE_CART', 'PURCHASE')
    ),
    dwell_time_ms bigint CHECK (dwell_time_ms >= 0),
    quantity integer CHECK (quantity > 0),
    properties jsonb NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(properties) = 'object'),
    occurred_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (num_nonnulls(user_id, session_id) >= 1)
);
CREATE INDEX events_user_time_idx ON interaction_events(user_id, occurred_at DESC);
CREATE INDEX events_session_time_idx ON interaction_events(session_id, occurred_at DESC);
CREATE INDEX events_product_time_idx ON interaction_events(product_id, occurred_at DESC);
CREATE INDEX events_request_idx ON interaction_events(recommendation_request_id);

CREATE FUNCTION store_touch_updated_at() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = clock_timestamp();
    RETURN NEW;
END;
$$;

DO $$
DECLARE table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY['products', 'product_variants', 'users', 'addresses', 'carts', 'cart_items', 'orders']
    LOOP
        EXECUTE format('CREATE TRIGGER touch_updated_at BEFORE UPDATE ON public.%I FOR EACH ROW EXECUTE FUNCTION public.store_touch_updated_at()', table_name);
    END LOOP;
END;
$$;

COMMIT;

-- PostgreSQL starter example: one row per H&M article (a color-specific item).
-- Run in an empty development database: psql "$DATABASE_URL" -f database/products-example.sql
-- product_code groups related articles; it is intentionally NOT unique.
-- Sizes and stock belong in separate tables when inventory is added.
BEGIN;

CREATE TABLE products (
    product_id          varchar(10) PRIMARY KEY,
    product_code        varchar(7) NOT NULL,
    name                text NOT NULL CHECK (btrim(name) <> ''),
    description         text,
    product_type_code   integer NOT NULL,
    product_type_name   text NOT NULL,
    product_group_name  text NOT NULL,
    color_code          integer NOT NULL,
    color_name          text NOT NULL,
    selling_price       numeric(12, 2),
    currency_code       varchar(3),
    is_active           boolean NOT NULL DEFAULT false,
    created_at          timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT products_id_format CHECK (product_id ~ '^[0-9]{10}$'),
    CONSTRAINT products_code_format CHECK (product_code ~ '^[0-9]{7}$'),
    CONSTRAINT products_price_valid CHECK (selling_price >= 0),
    CONSTRAINT products_currency_format CHECK (currency_code ~ '^[A-Z]{3}$'),
    CONSTRAINT products_price_currency_pair CHECK (
        (selling_price IS NULL AND currency_code IS NULL)
        OR (selling_price IS NOT NULL AND currency_code IS NOT NULL)
    ),
    CONSTRAINT products_active_requires_price CHECK (
        NOT is_active OR (selling_price IS NOT NULL AND currency_code IS NOT NULL)
    )
);

CREATE INDEX products_product_code_idx ON products (product_code);
CREATE INDEX products_product_type_code_idx ON products (product_type_code);

-- Keep updated_at correct for updates from Java and SQL alike.
CREATE FUNCTION set_products_updated_at() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

CREATE TRIGGER products_updated_at
BEFORE UPDATE ON products
FOR EACH ROW EXECUTE FUNCTION set_products_updated_at();

-- Real catalog metadata from the first three rows of articles.csv.
-- Selling prices/currency are absent from that file, so these items start inactive.
INSERT INTO products (
    product_id, product_code, name, description,
    product_type_code, product_type_name, product_group_name, color_code, color_name
) VALUES
    ('0108775015', '0108775', 'Strap top',
     'Jersey top with narrow shoulder straps.',
     253, 'Vest top', 'Garment Upper body', 9, 'Black'),
    ('0108775044', '0108775', 'Strap top',
     'Jersey top with narrow shoulder straps.',
     253, 'Vest top', 'Garment Upper body', 10, 'White'),
    ('0108775051', '0108775', 'Strap top (1)',
     'Jersey top with narrow shoulder straps.',
     253, 'Vest top', 'Garment Upper body', 11, 'Off White');

COMMIT;

SELECT product_id, product_code, name, color_name, selling_price, is_active
FROM products
ORDER BY product_id;

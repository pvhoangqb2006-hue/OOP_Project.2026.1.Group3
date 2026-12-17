-- Run with: psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f database/create-staging-articles.sql
-- Columns match articles.csv in its original order. Keep source values as text;
-- validate and cast them when inserting into the products table.
-- This script preserves an existing staging table and its contents.
BEGIN;

CREATE TABLE IF NOT EXISTS staging_articles (
    article_id                     text,
    product_code                   text,
    prod_name                      text,
    product_type_no                text,
    product_type_name              text,
    product_group_name             text,
    graphical_appearance_no        text,
    graphical_appearance_name      text,
    colour_group_code              text,
    colour_group_name              text,
    perceived_colour_value_id      text,
    perceived_colour_value_name    text,
    perceived_colour_master_id     text,
    perceived_colour_master_name   text,
    department_no                  text,
    department_name                text,
    index_code                     text,
    index_name                     text,
    index_group_no                 text,
    index_group_name               text,
    section_no                     text,
    section_name                   text,
    garment_group_no               text,
    garment_group_name             text,
    detail_desc                    text
);

COMMENT ON TABLE staging_articles IS
    'Raw H&M articles.csv import; validate and transform before merging into products.';

COMMIT;

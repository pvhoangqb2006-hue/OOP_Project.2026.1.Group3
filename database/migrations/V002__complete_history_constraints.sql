-- Apply after the initial bulk import, or immediately after V001 on an empty database.
BEGIN;
SET LOCAL search_path = public, pg_catalog;

ALTER TABLE historical_purchases
    ADD CONSTRAINT historical_purchases_customer_fk FOREIGN KEY (dataset_customer_id) REFERENCES dataset_customers(id) NOT VALID,
    ADD CONSTRAINT historical_purchases_product_fk FOREIGN KEY (product_id) REFERENCES products(id) NOT VALID,
    ADD CONSTRAINT historical_purchases_import_fk FOREIGN KEY (import_batch_id) REFERENCES import_batches(id) NOT VALID;

ALTER TABLE historical_purchases VALIDATE CONSTRAINT historical_purchases_customer_fk;
ALTER TABLE historical_purchases VALIDATE CONSTRAINT historical_purchases_product_fk;
ALTER TABLE historical_purchases VALIDATE CONSTRAINT historical_purchases_import_fk;

CREATE INDEX history_customer_date_idx ON historical_purchases(dataset_customer_id, purchased_on DESC);
CREATE INDEX history_product_date_idx ON historical_purchases(product_id, purchased_on DESC);
CREATE INDEX history_import_idx ON historical_purchases(import_batch_id);
CREATE INDEX history_date_brin_idx ON historical_purchases USING brin(purchased_on);

COMMENT ON TABLE historical_purchases IS
    'Historical H&M purchases with validated foreign keys. Repeated source rows and decimal prices are preserved.';
COMMIT;

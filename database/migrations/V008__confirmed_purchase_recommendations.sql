BEGIN;

SELECT pg_advisory_xact_lock(hashtext('fashion_store_v008_confirmed_purchase_recommendations'));

-- Existing V007 rows describe paid, delivered orders; confirmed orders are backfilled by the backend.
ALTER TABLE public.backend_recommendation_purchases
    ADD COLUMN IF NOT EXISTS settled boolean NOT NULL DEFAULT true;

COMMIT;

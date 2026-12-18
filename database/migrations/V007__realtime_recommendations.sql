BEGIN;

SELECT pg_advisory_xact_lock(hashtext('fashion_store_v007_realtime_recommendations'));

-- A monotonic revision lets any backend process validate its local read snapshot.
ALTER TABLE public.backend_store_state ADD COLUMN IF NOT EXISTS state_revision bigint NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION public.bump_backend_store_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  NEW.state_revision := OLD.state_revision + 1;
  RETURN NEW;
END;
$$;
DROP TRIGGER IF EXISTS backend_store_revision_trigger ON public.backend_store_state;
CREATE TRIGGER backend_store_revision_trigger BEFORE UPDATE OF payload ON public.backend_store_state
FOR EACH ROW EXECUTE FUNCTION public.bump_backend_store_revision();

CREATE TABLE IF NOT EXISTS public.backend_recommendation_records (
    request_id text PRIMARY KEY,
    placement text NOT NULL CHECK (placement IN ('HOME','PERSONALIZED','RELATED','CART')),
    owner_key text,
    anchor_product_id text,
    component_version text NOT NULL,
    product_ids text[] NOT NULL,
    fallback_reason text,
    latency_millis bigint NOT NULL CHECK (latency_millis >= 0),
    created_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS backend_rec_owner_time_idx ON public.backend_recommendation_records(owner_key, created_at DESC);
CREATE INDEX IF NOT EXISTS backend_rec_created_idx ON public.backend_recommendation_records(created_at DESC);
CREATE TABLE IF NOT EXISTS public.backend_behavior_profiles (
    owner_key text PRIMARY KEY,
    payload bytea NOT NULL CHECK (octet_length(payload) > 0)
);
CREATE INDEX IF NOT EXISTS backend_events_recommendation_time_idx ON public.backend_interaction_events(occurred_at DESC)
    WHERE event_type IN ('VIEW','CLICK','FAVORITE','ADD_TO_CART');
CREATE INDEX IF NOT EXISTS backend_events_recommendation_owner_time_idx ON public.backend_interaction_events(owner_key, occurred_at DESC)
    WHERE event_type IN ('VIEW','CLICK','FAVORITE','ADD_TO_CART');

-- Read projection of paid, delivered web-store orders. Historical H&M identities stay separate.
CREATE TABLE IF NOT EXISTS public.backend_recommendation_purchases (
    order_id text NOT NULL,
    customer_id text NOT NULL,
    product_id text NOT NULL,
    placed_at timestamptz NOT NULL,
    PRIMARY KEY (order_id, product_id)
);
CREATE INDEX IF NOT EXISTS backend_rec_purchase_customer_date_idx ON public.backend_recommendation_purchases(customer_id, placed_at DESC);
CREATE INDEX IF NOT EXISTS backend_rec_purchase_date_idx ON public.backend_recommendation_purchases(placed_at DESC);
CREATE INDEX IF NOT EXISTS backend_rec_purchase_product_idx ON public.backend_recommendation_purchases(product_id, order_id);

COMMIT;

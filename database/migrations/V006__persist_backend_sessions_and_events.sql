BEGIN;

SELECT pg_advisory_xact_lock(hashtext('fashion_store_v006_sessions_and_events'));

-- Spring Session's PostgreSQL schema with the storefront's table names.
CREATE TABLE IF NOT EXISTS public.backend_http_session (
    primary_id char(36) PRIMARY KEY,
    session_id char(36) NOT NULL UNIQUE,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval integer NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name varchar(100)
);
CREATE INDEX IF NOT EXISTS backend_http_session_expiry_idx
    ON public.backend_http_session (expiry_time);
CREATE INDEX IF NOT EXISTS backend_http_session_principal_idx
    ON public.backend_http_session (principal_name);

CREATE TABLE IF NOT EXISTS public.backend_http_session_attributes (
    session_primary_id char(36) NOT NULL
        REFERENCES public.backend_http_session (primary_id) ON DELETE CASCADE,
    attribute_name varchar(200) NOT NULL,
    attribute_bytes bytea NOT NULL,
    PRIMARY KEY (session_primary_id, attribute_name)
);

-- The backend uses its own product and owner IDs, including anonymous profiles.
CREATE TABLE IF NOT EXISTS public.backend_interaction_events (
    event_id text PRIMARY KEY,
    owner_key text NOT NULL,
    event_type text NOT NULL,
    product_id text NOT NULL,
    recommendation_request_id text,
    dwell_ms bigint CHECK (dwell_ms >= 0),
    occurred_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL,
    from_backend boolean NOT NULL,
    fingerprint text NOT NULL
);
CREATE INDEX IF NOT EXISTS backend_interaction_events_owner_time_idx
    ON public.backend_interaction_events (owner_key, occurred_at DESC);

COMMIT;

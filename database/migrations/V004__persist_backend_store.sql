-- Store the transactional domain graph used by the backend HTTP APIs.
BEGIN;

CREATE TABLE public.backend_store_state (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    payload bytea CHECK (payload IS NULL OR octet_length(payload) > 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO public.backend_store_state DEFAULT VALUES;

COMMIT;

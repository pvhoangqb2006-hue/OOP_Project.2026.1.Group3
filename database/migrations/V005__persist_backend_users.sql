BEGIN;

-- Local launchers can apply this upgrade to an existing volume on startup.
SELECT pg_advisory_xact_lock(hashtext('fashion_store_v005_backend_users'));

-- Support databases that previously installed V004 without the catalog schema.
CREATE TABLE IF NOT EXISTS public.users (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email text NOT NULL UNIQUE CHECK (email = lower(btrim(email)) AND position('@' IN email) > 1),
    password_hash text NOT NULL CHECK (btrim(password_hash) <> ''),
    display_name text NOT NULL CHECK (btrim(display_name) <> ''),
    role varchar(16) NOT NULL DEFAULT 'CUSTOMER',
    status varchar(16) NOT NULL DEFAULT 'ACTIVE',
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.users'::regclass AND conname = 'users_backend_details_check'
    ) THEN
        ALTER TABLE public.users
            ADD COLUMN backend_user_id uuid UNIQUE,
            ADD COLUMN phone text,
            ADD COLUMN staff_position text,
            DROP CONSTRAINT IF EXISTS users_role_check,
            DROP CONSTRAINT IF EXISTS users_status_check,
            ADD CONSTRAINT users_role_check
                CHECK (role IN ('CUSTOMER', 'ADMIN', 'STAFF', 'MANAGER')),
            ADD CONSTRAINT users_status_check
                CHECK (status IN ('ACTIVE', 'DISABLED', 'LOCKED', 'DELETED')),
            ADD CONSTRAINT users_backend_details_check CHECK (
                backend_user_id IS NULL OR (
                    phone IS NOT NULL
                    AND ((role = 'CUSTOMER' AND staff_position IS NULL)
                        OR (role IN ('STAFF', 'MANAGER') AND staff_position IS NOT NULL))
                    AND status IN ('ACTIVE', 'LOCKED', 'DELETED')
                )
            );
    END IF;
END
$$;

COMMIT;

\set ON_ERROR_STOP on

BEGIN;

DO $guard$
BEGIN
    IF current_database() <> 'wj_demo'
        OR current_user <> 'wj_demo'
    THEN
        RAISE EXCEPTION 'Unexpected provisioning identity';
    END IF;
END
$guard$;

SET LOCAL password_encryption = 'scram-sha-256';

CREATE ROLE wj_demo_app
    LOGIN
    NOSUPERUSER
    NOCREATEDB
    NOCREATEROLE
    NOINHERIT
    NOREPLICATION
    NOBYPASSRLS
    CONNECTION LIMIT 10
    PASSWORD :'app_password';

REVOKE ALL ON DATABASE wj_demo FROM PUBLIC;

GRANT CONNECT ON DATABASE wj_demo TO wj_demo_app;

REVOKE ALL ON SCHEMA public FROM PUBLIC;

GRANT USAGE ON SCHEMA public TO wj_demo_app;

REVOKE CONNECT ON DATABASE postgres FROM PUBLIC;
REVOKE CONNECT ON DATABASE template1 FROM PUBLIC;

GRANT SELECT ON demo_admission_gate TO wj_demo_app;

-- UPDATE privilege is required for SELECT FOR UPDATE.
GRANT UPDATE (id) ON demo_admission_gate TO wj_demo_app;

GRANT SELECT ON demo_sessions TO wj_demo_app;

GRANT INSERT (
    workspace_id,
    credential_digest,
    created_at,
    expires_at
) ON demo_sessions TO wj_demo_app;

GRANT UPDATE (revoked_at)
    ON demo_sessions TO wj_demo_app;

COMMIT;

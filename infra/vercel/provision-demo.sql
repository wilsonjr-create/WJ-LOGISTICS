-- Execute once in the dedicated, empty Supabase project as postgres.
-- The restricted login is enabled later with a secret stored only in Vercel.
BEGIN;
DO $$ BEGIN
  IF current_database() <> 'postgres' OR current_user <> 'postgres' THEN
    RAISE EXCEPTION 'Unexpected cloud provisioning identity';
  END IF;
  IF EXISTS (SELECT 1 FROM pg_namespace WHERE nspname = 'wj_demo')
      OR EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'wj_demo_app') THEN
    RAISE EXCEPTION 'Cloud demo schema or role already exists';
  END IF;
END $$;
CREATE ROLE wj_demo_app NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS CONNECTION LIMIT 10;
CREATE SCHEMA wj_demo AUTHORIZATION postgres;
REVOKE ALL ON SCHEMA wj_demo FROM PUBLIC, anon, authenticated, service_role;
SET LOCAL search_path TO wj_demo, pg_catalog;
-- Apply only to the dedicated demonstration database.
-- This location is not part of private identity Flyway migrations.

CREATE TABLE demo_admission_gate (
    id SMALLINT PRIMARY KEY,
    CONSTRAINT ck_demo_admission_gate CHECK (id = 1)
);

INSERT INTO demo_admission_gate (id) VALUES (1);

CREATE TABLE demo_sessions (
    workspace_id UUID PRIMARY KEY,
    credential_digest VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE,

    CONSTRAINT ck_demo_credential_digest
        CHECK (credential_digest ~ '^[a-f0-9]{64}$'),

    CONSTRAINT ck_demo_session_expiration
        CHECK (expires_at = created_at + INTERVAL '30 minutes'),

    CONSTRAINT ck_demo_session_revocation
        CHECK (
            revoked_at IS NULL
            OR (
                revoked_at >= created_at
                AND revoked_at < expires_at
            )
        )
);

CREATE INDEX idx_demo_sessions_active_expiration
    ON demo_sessions (expires_at)
    WHERE revoked_at IS NULL;

-- A revoked demo session must never become active again.
-- Applies exclusively to the isolated demonstration database.

CREATE FUNCTION wj_demo.enforce_demo_session_revocation()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = pg_catalog
AS $function$
BEGIN
    IF OLD.revoked_at IS NOT NULL
       AND NEW.revoked_at IS DISTINCT FROM OLD.revoked_at
    THEN
        RAISE EXCEPTION
            'Demo session revocation is irreversible'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$function$;

CREATE TRIGGER trg_demo_session_irreversible_revocation
BEFORE UPDATE OF revoked_at
ON wj_demo.demo_sessions
FOR EACH ROW
EXECUTE FUNCTION wj_demo.enforce_demo_session_revocation();

ALTER TABLE wj_demo.demo_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE wj_demo.demo_admission_gate ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON ALL TABLES IN SCHEMA wj_demo FROM PUBLIC, anon, authenticated, service_role, wj_demo_app;
REVOKE ALL ON FUNCTION wj_demo.enforce_demo_session_revocation() FROM PUBLIC, anon, authenticated, service_role, wj_demo_app;
GRANT USAGE ON SCHEMA wj_demo TO wj_demo_app;
GRANT SELECT ON wj_demo.demo_sessions TO wj_demo_app;
GRANT INSERT (workspace_id, credential_digest, created_at, expires_at) ON wj_demo.demo_sessions TO wj_demo_app;
GRANT UPDATE (revoked_at) ON wj_demo.demo_sessions TO wj_demo_app;
GRANT SELECT ON wj_demo.demo_admission_gate TO wj_demo_app;
GRANT UPDATE (id) ON wj_demo.demo_admission_gate TO wj_demo_app;
CREATE POLICY demo_session_read ON wj_demo.demo_sessions FOR SELECT TO wj_demo_app USING (true);
CREATE POLICY demo_session_issue ON wj_demo.demo_sessions FOR INSERT TO wj_demo_app WITH CHECK (revoked_at IS NULL);
CREATE POLICY demo_session_revoke ON wj_demo.demo_sessions FOR UPDATE TO wj_demo_app USING (true) WITH CHECK (true);
CREATE POLICY demo_gate_read ON wj_demo.demo_admission_gate FOR SELECT TO wj_demo_app USING (true);
CREATE POLICY demo_gate_lock ON wj_demo.demo_admission_gate FOR UPDATE TO wj_demo_app USING (id = 1) WITH CHECK (id = 1);
ALTER ROLE wj_demo_app SET search_path TO wj_demo, pg_catalog;
ALTER ROLE wj_demo_app SET statement_timeout TO '10s';
ALTER ROLE wj_demo_app SET lock_timeout TO '3s';
COMMIT;

-- Provision once, exclusively in the isolated demo database.
BEGIN;

SET LOCAL search_path = pg_catalog;
SET LOCAL lock_timeout = '2s';
SET LOCAL statement_timeout = '15s';

DO $guard$
BEGIN
    IF current_database() <> 'wj_demo'
       OR current_user <> 'wj_demo'
       OR session_user <> 'wj_demo'
    THEN
        RAISE EXCEPTION 'Unexpected provisioning identity';
    END IF;

    IF (SELECT string_agg(version, ',' ORDER BY installed_rank)
        FROM public.flyway_schema_history WHERE success)
        IS DISTINCT FROM '1,2'
    THEN
        RAISE EXCEPTION 'Unexpected migration history';
    END IF;

    IF has_table_privilege(
        'wj_demo_app', 'public.demo_sessions', 'DELETE,TRUNCATE'
    ) THEN
        RAISE EXCEPTION 'Unsafe application privileges';
    END IF;
END
$guard$;

CREATE ROLE wj_demo_retention_owner
    NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE
    NOINHERIT NOREPLICATION NOBYPASSRLS;

CREATE ROLE wj_demo_maintenance
    NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE
    NOINHERIT NOREPLICATION NOBYPASSRLS
    CONNECTION LIMIT 2;

CREATE SCHEMA demo_maintenance;
REVOKE ALL ON SCHEMA demo_maintenance FROM PUBLIC;

GRANT USAGE ON SCHEMA public TO wj_demo_retention_owner;
GRANT SELECT, DELETE ON public.demo_sessions
    TO wj_demo_retention_owner;

-- PostgreSQL row locking requires UPDATE on at least one column.
GRANT UPDATE (revoked_at) ON public.demo_sessions
    TO wj_demo_retention_owner;

GRANT USAGE, CREATE ON SCHEMA demo_maintenance
    TO wj_demo_retention_owner;

CREATE FUNCTION demo_maintenance.purge_expired_sessions()
RETURNS integer
LANGUAGE sql
SECURITY DEFINER
SET search_path = pg_catalog, pg_temp
SET lock_timeout = '2s'
AS $function$
    WITH candidates AS (
        SELECT workspace_id
        FROM public.demo_sessions
        WHERE expires_at <= statement_timestamp() - interval '24 hours'
        ORDER BY expires_at, workspace_id
        LIMIT 500
        FOR UPDATE SKIP LOCKED
    ), removed AS (
        DELETE FROM public.demo_sessions AS s
        USING candidates AS c
        WHERE s.workspace_id = c.workspace_id
        RETURNING s.workspace_id
    )
    SELECT count(*)::integer FROM removed;
$function$;

ALTER FUNCTION demo_maintenance.purge_expired_sessions()
    OWNER TO wj_demo_retention_owner;

REVOKE CREATE ON SCHEMA demo_maintenance
    FROM wj_demo_retention_owner;

REVOKE ALL ON FUNCTION demo_maintenance.purge_expired_sessions()
    FROM PUBLIC, wj_demo_app;

GRANT CONNECT ON DATABASE wj_demo TO wj_demo_maintenance;
GRANT USAGE ON SCHEMA demo_maintenance TO wj_demo_maintenance;
GRANT EXECUTE ON FUNCTION demo_maintenance.purge_expired_sessions()
    TO wj_demo_maintenance;

COMMIT;

-- Owner-only maintenance for the isolated demonstration database.
-- Never run as part of visitor request processing.

BEGIN;

SET LOCAL lock_timeout = '2s';
SET LOCAL statement_timeout = '15s';
SET LOCAL search_path = pg_catalog;

DO $guard$
BEGIN
    IF current_database() <> 'wj_demo'
       OR current_user <> 'wj_demo'
       OR session_user <> 'wj_demo'
       OR NOT EXISTS (
           SELECT 1 FROM pg_catalog.pg_database
           WHERE datname = current_database()
             AND pg_get_userbyid(datdba) = 'wj_demo'
       )
    THEN
        RAISE EXCEPTION 'Unexpected maintenance identity';
    END IF;

    IF (
        SELECT string_agg(version, ',' ORDER BY installed_rank)
        FROM public.flyway_schema_history WHERE success
    ) IS DISTINCT FROM '1,2'
    THEN
        RAISE EXCEPTION 'Unexpected demo migration history';
    END IF;

    IF has_table_privilege(
        'wj_demo_app', 'public.demo_sessions', 'DELETE,TRUNCATE'
    )
    THEN
        RAISE EXCEPTION 'Unsafe runtime permissions';
    END IF;
END
$guard$;

WITH candidates AS (
    SELECT workspace_id
    FROM public.demo_sessions
    WHERE expires_at <= statement_timestamp() - INTERVAL '24 hours'
    ORDER BY expires_at, workspace_id
    LIMIT 500
    FOR UPDATE SKIP LOCKED
), removed AS (
    DELETE FROM public.demo_sessions AS s
    USING candidates AS c
    WHERE s.workspace_id = c.workspace_id
    RETURNING s.workspace_id
)
SELECT 'WJ: DEMO_RETENTION_DELETED: ' || count(*)
FROM removed;

COMMIT;

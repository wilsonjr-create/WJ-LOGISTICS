\set ON_ERROR_STOP on

BEGIN;

DO $guard$
BEGIN
    IF current_database() <> 'wj_demo'
        OR current_user <> 'wj_demo'
        OR session_user <> 'wj_demo'
        OR NOT EXISTS (
            SELECT 1
            FROM pg_catalog.pg_database
            WHERE datname = current_database()
              AND pg_get_userbyid(datdba) = 'wj_demo'
        )
    THEN
        RAISE EXCEPTION 'Unexpected provisioning identity';
    END IF;

    IF to_regclass('public.demo_sessions') IS NULL
        OR to_regclass('public.demo_admission_gate') IS NULL
        OR to_regclass('public.flyway_schema_history') IS NULL
    THEN
        RAISE EXCEPTION 'Required demo migration schema missing';
    END IF;

    IF (
        SELECT string_agg(
            version, ',' ORDER BY installed_rank
        )
        FROM public.flyway_schema_history
        WHERE success
    ) IS DISTINCT FROM '1,2'
    THEN
        RAISE EXCEPTION 'Unexpected demo migration history';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_catalog.pg_trigger
        WHERE tgname =
            'trg_demo_session_irreversible_revocation'
          AND tgrelid =
            'public.demo_sessions'::regclass
          AND tgfoid =
            'public.enforce_demo_session_revocation()'
                ::regprocedure
          AND tgenabled = 'O'
          AND NOT tgisinternal
    )
    THEN
        RAISE EXCEPTION 'Demo revocation protection missing';
    END IF;
END
$guard$;

SELECT pg_advisory_xact_lock(35351001);

SET LOCAL password_encryption = 'scram-sha-256';

SELECT EXISTS (
    SELECT 1
    FROM pg_catalog.pg_roles
    WHERE rolname = 'wj_demo_app'
) AS role_exists
\gset

\if :role_exists

    \echo WJ: EXISTING_RUNTIME_ROLE_RETAINED

\else

    SELECT :'app_password' ~ '^[a-f0-9]{64}$'
        AS valid_password
    \gset

    \if :valid_password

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

        \echo WJ: RUNTIME_ROLE_CREATED

    \else

        DO $invalid$
        BEGIN
            RAISE EXCEPTION 'Invalid runtime credential format';
        END
        $invalid$;

    \endif

\endif

DO $role_guard$
DECLARE
    runtime_oid oid;
BEGIN
    SELECT oid INTO runtime_oid
    FROM pg_catalog.pg_roles
    WHERE rolname = 'wj_demo_app'
      AND rolcanlogin
      AND NOT rolsuper
      AND NOT rolcreatedb
      AND NOT rolcreaterole
      AND NOT rolinherit
      AND NOT rolreplication
      AND NOT rolbypassrls
      AND rolconnlimit = 10;

    IF runtime_oid IS NULL THEN
        RAISE EXCEPTION 'Unexpected runtime role configuration';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM pg_catalog.pg_auth_members
        WHERE member = runtime_oid
           OR roleid = runtime_oid
    )
    THEN
        RAISE EXCEPTION 'Unexpected runtime role membership';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM pg_catalog.pg_database
        WHERE datdba = runtime_oid
    )
    OR EXISTS (
        SELECT 1
        FROM pg_catalog.pg_namespace
        WHERE nspowner = runtime_oid
    )
    OR EXISTS (
        SELECT 1
        FROM pg_catalog.pg_class
        WHERE relowner = runtime_oid
    )
    THEN
        RAISE EXCEPTION 'Unexpected runtime object ownership';
    END IF;
END
$role_guard$;

REVOKE ALL ON DATABASE wj_demo FROM PUBLIC;

GRANT CONNECT ON DATABASE wj_demo TO wj_demo_app;

REVOKE ALL ON SCHEMA public FROM PUBLIC;

GRANT USAGE ON SCHEMA public TO wj_demo_app;

REVOKE CONNECT ON DATABASE postgres FROM PUBLIC;
REVOKE CONNECT ON DATABASE template1 FROM PUBLIC;

GRANT SELECT
    ON public.demo_admission_gate
    TO wj_demo_app;

GRANT UPDATE (id)
    ON public.demo_admission_gate
    TO wj_demo_app;

GRANT SELECT
    ON public.demo_sessions
    TO wj_demo_app;

GRANT INSERT (
    workspace_id,
    credential_digest,
    created_at,
    expires_at
)
    ON public.demo_sessions
    TO wj_demo_app;

GRANT UPDATE (revoked_at)
    ON public.demo_sessions
    TO wj_demo_app;

DO $permissions_guard$
BEGIN
    IF NOT has_database_privilege(
        'wj_demo_app', 'wj_demo', 'CONNECT'
    )
    OR has_database_privilege(
        'wj_demo_app', 'wj_demo', 'CREATE,TEMPORARY'
    )
    OR has_database_privilege(
        'wj_demo_app', 'postgres', 'CONNECT'
    )
    OR has_database_privilege(
        'wj_demo_app', 'template1', 'CONNECT'
    )
    OR NOT has_schema_privilege(
        'wj_demo_app', 'public', 'USAGE'
    )
    OR has_schema_privilege(
        'wj_demo_app', 'public', 'CREATE'
    )
    OR NOT has_table_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'SELECT'
    )
    OR NOT has_table_privilege(
        'wj_demo_app',
        'public.demo_admission_gate',
        'SELECT'
    )
    OR NOT has_column_privilege(
        'wj_demo_app',
        'public.demo_admission_gate',
        'id', 'UPDATE'
    )
    OR NOT has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'workspace_id', 'INSERT'
    )
    OR NOT has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'credential_digest', 'INSERT'
    )
    OR NOT has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'created_at', 'INSERT'
    )
    OR NOT has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'expires_at', 'INSERT'
    )
    OR NOT has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'revoked_at', 'UPDATE'
    )
    OR has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'revoked_at', 'INSERT'
    )
    OR has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'workspace_id', 'UPDATE'
    )
    OR has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'credential_digest', 'UPDATE'
    )
    OR has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'created_at', 'UPDATE'
    )
    OR has_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'expires_at', 'UPDATE'
    )
    OR has_table_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'DELETE,TRUNCATE,TRIGGER,REFERENCES,INSERT,UPDATE'
    )
    OR has_table_privilege(
        'wj_demo_app',
        'public.demo_admission_gate',
        'DELETE,TRUNCATE,TRIGGER,REFERENCES,INSERT,UPDATE'
    )
    OR has_any_column_privilege(
        'wj_demo_app',
        'public.demo_admission_gate',
        'INSERT,REFERENCES'
    )
    OR has_any_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'REFERENCES'
    )
    OR has_table_privilege(
        'wj_demo_app',
        'public.flyway_schema_history',
        'SELECT,INSERT,UPDATE,DELETE,TRUNCATE,TRIGGER,REFERENCES'
    )
    OR has_any_column_privilege(
        'wj_demo_app',
        'public.flyway_schema_history',
        'SELECT,INSERT,UPDATE,REFERENCES'
    )
    THEN
        RAISE EXCEPTION 'Unexpected runtime permissions';
    END IF;

    IF has_database_privilege(
        'wj_demo_app', 'wj_demo',
        'CONNECT WITH GRANT OPTION'
    )
    OR has_schema_privilege(
        'wj_demo_app', 'public',
        'USAGE WITH GRANT OPTION'
    )
    OR has_table_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'SELECT WITH GRANT OPTION'
    )
    OR has_table_privilege(
        'wj_demo_app',
        'public.demo_admission_gate',
        'SELECT WITH GRANT OPTION'
    )
    OR has_any_column_privilege(
        'wj_demo_app',
        'public.demo_sessions',
        'INSERT WITH GRANT OPTION,UPDATE WITH GRANT OPTION'
    )
    OR has_any_column_privilege(
        'wj_demo_app',
        'public.demo_admission_gate',
        'UPDATE WITH GRANT OPTION'
    )
    THEN
        RAISE EXCEPTION 'Unexpected runtime grant options';
    END IF;
END
$permissions_guard$;

COMMIT;

\echo WJ: IDEMPOTENT_RUNTIME_PERMISSIONS_VERIFIED

-- Apply only in the dedicated cloud demo project, after provision-demo.sql.
-- Owner-only maintenance: no DELETE grant or cron privileges for wj_demo_app.
BEGIN;
DO $guard$ BEGIN
 IF current_database() <> 'postgres' OR current_user <> 'postgres' OR to_regclass('wj_demo.demo_sessions') IS NULL THEN
  RAISE EXCEPTION 'Unexpected retention target';
 END IF;
END $guard$;
CREATE EXTENSION IF NOT EXISTS pg_cron WITH SCHEMA pg_catalog;
GRANT USAGE ON SCHEMA cron TO postgres;
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA cron TO postgres;
-- Daily, local to the database scheduler. Sessions expired for at least 24 hours only.
SELECT cron.schedule('wj-demo-expired-sessions-daily','15 3 * * *',$job$
DELETE FROM wj_demo.demo_sessions
WHERE expires_at < now() - interval '24 hours';
$job$);
COMMIT;

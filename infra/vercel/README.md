# Vercel / Supabase demo experiment

This deployment-only branch preserves the authenticated application and the validated local Compose layout. It builds a single HTTP container from the original React demo and Java session/route classes. It is **not** an equivalent deployment of the full private microservice stack and has not yet completed hosted integration validation. Vercel Container Runtime is beta; use Hobby quotas only and do not upgrade the account.

## Setup boundary

Use a dedicated PostgreSQL project, never a production or unrelated Supabase project. Apply `provision-demo.sql` once under the project's owner after verifying that the `wj_demo` schema and role are absent. This is an explicit cloud-specific migration, derived from the two original demo migrations. It places both tables in a non-exposed schema and enables RLS policies solely for the app role. The app cannot delete sessions, truncate tables, modify identity fields, or create objects. The role starts with NOLOGIN; enable it with a random distinct password only after configuring that secret securely in the deployment platform. Do not store passwords, connection strings or raw session credentials in Git.

Required environment variables (server only):

- `WJ_DEMO_DB_HOST`: actual Supabase *Session pooler* host, supplied from Connect settings (not guessed).
- `WJ_DEMO_DB_PROJECT_REF`: dedicated project reference.
- `WJ_DEMO_DB_PASSWORD`: sensitive password for `wj_demo_app` (64 lowercase hex characters).
- `PORT`: `8080` (or platform-injected HTTP port).
- Vercel system variables `VERCEL_ENV`, `VERCEL_URL`, `VERCEL_PROJECT_PRODUCTION_URL` must be available at runtime. The preview or production origin is selected from these, never from untrusted request headers. No alias other than the selected canonical origin is supported for session writes.

The connection uses IPv4 session pooler port 5432 and the publicly distributed Supabase root CA with `sslmode=verify-full`. The non-root Java launcher checks the database role, grants, schema, trigger and RLS before binding to HTTP. Public HTTPS terminates at Vercel. Only demo frontend routes and same-origin demo session/workspace requests are exposed; no authenticated private routes, metrics, Postgres listener or management endpoints are published. Original Java session service, JDBC store, browser cookie and workspace rules are reused. The transport-peer admission limiter remains conservative; proxy sharing and serverless scaling require testing and edge request-rate limits before a stable public rollout.

## Validation and rollout

1. Build the exact branch via Vercel's container preset. Build stages run frontend full `check`, demo build, Maven packaging and Java 25 launcher compilation; the CI workflow remains separate. The format-only route JSON adjustment must preserve parsed data.
2. Verify database TLS and role checks via runtime startup; confirm only the expected pages and API methods exist. Verify anonymous session/workspace requests return 401, forbidden origin or credential requests return 403, session create/read/revoke behavior, and workspace isolation. Confirm secure HTTP-only cookie and no credential or private API data in assets or responses.
3. Validate actual user interactions in the HTTPS demo and ensure runtime resource usage remains within the Hobby/free database limits. Do not promote a merely successful build. Set up and validate a bounded retention task and edge rate limit before public launch; the current draft does not provision a scheduler. Original local retention worker and security evidence do not automatically cover this cloud experiment.
4. Document the hosted result separately from the historical validated source release. If the platform rejects container runtime or source linking, report the blocker; do not change repository visibility, disable security, or pay for a higher plan.

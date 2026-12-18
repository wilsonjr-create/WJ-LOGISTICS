# WJ Logistics — First Hosted Demo Release

[Project overview](../../README.md) · [Launch public demo](https://wj-logistics-demo.vercel.app/)

## Release record

| Item | Value |
| --- | --- |
| Release date | 17 December 2026, America/Sao_Paulo (18 December UTC) |
| Production URL | https://wj-logistics-demo.vercel.app/ |
| Environment | Vercel production, Hobby plan |
| Persistence | Dedicated Supabase Free PostgreSQL project |
| Source branch | `deploy/vercel-demo` |
| Deployed source | [`854888873e3da18006e17a800b2d0a0a04b97e74`](https://github.com/wilsonjr-create/WJ-LOGISTICS/tree/854888873e3da18006e17a800b2d0a0a04b97e74) |
| Local release baseline | [`26642914af23f984ecdefa86c58c66c2d3917a89`](https://github.com/wilsonjr-create/WJ-LOGISTICS/tree/26642914af23f984ecdefa86c58c66c2d3917a89) |
| Deployment state | READY; canonical production alias assigned |
| Reviewed build | Frontend full quality check and demo bundle; selected Java modules packaged; non-root Java 25 runtime |

This is a hosted release of the isolated demonstration, not a deployment of the complete enterprise platform. The local release's artifact-level security and test results are [separately recorded](2026-12-17.md) and must not be attributed to a different set of hosted runtime artifacts.

## Build provenance

The hosted source uses a dedicated [Dockerfile](https://github.com/wilsonjr-create/WJ-LOGISTICS/blob/854888873e3da18006e17a800b2d0a0a04b97e74/Dockerfile.vercel) and [Java launcher](https://github.com/wilsonjr-create/WJ-LOGISTICS/blob/854888873e3da18006e17a800b2d0a0a04b97e74/infra/vercel/DemoCloudMain.java).

- Node 26.13.1 installs the locked frontend dependencies, executes `npm run check` and builds the demo mode.
- Maven packages the identity and gateway modules with Java 25. The hosted packaging invocation skips backend tests; the 1,648 backend tests belong to the separately validated local release.
- The runtime includes the selected demo classes and compiled React assets, not a running identity/operations/gateway microservice mesh.
- The final container uses non-root UID/GID 10001 and connects to the dedicated database with a restricted role.

## Recorded acceptance evidence

| Check | Observed result |
| --- | --- |
| Production build | Vercel READY after container build; frontend quality gates passed; Maven BUILD SUCCESS |
| Public access | Landing page loaded at canonical HTTPS URL without Vercel authentication |
| Visitor admission | Explore Live Demo opened the operational dashboard directly, without a redundant start page or a registration step |
| Scenario data | Four deliveries and their linked driver, truck and cargo records rendered; map, route progress and metrics were present |
| Reload | Same delivery reference and expiry remained after refresh |
| PostgreSQL lifecycle | Before/after query showed one new demo-session record after public admission; no session credentials were inspected |
| Runtime identity | Startup log reported `WJ: CLOUD_DEMO_STARTED_WITH_RESTRICTED_ROLE` |
| Weather and theme | City temperatures and conditions rendered, city rotation and theme switching worked |
| WAF preview test | Ten invalid session-creation POSTs returned 403, then two returned 429 |
| WAF production configuration | Active rule verified: POST, exact path `/api/demo/v1/session`, 10 requests per IP per 60 seconds, applied to all environments |
| Runtime error scan | No error/fatal log records returned in the first post-deploy inspection window |

The preview acceptance also exercised dispatch, simulated notices, driver registration, reload persistence, session isolation and session termination. These checks preceded the production rollout; the table above distinguishes the production smoke test from preview-specific verification. The public dashboard's vehicle positions are simulated, not live GPS.

## Access and persistence

- HTTPS terminates at Vercel. Session writes are scoped to the canonical origin and protected by the demo request contract.
- The database connection uses the Supabase IPv4 session pooler, a dedicated restricted login and `sslmode=verify-full`.
- Cloud provisioning separates the non-exposed `wj_demo` schema from unrelated projects, enables row-level security and denies broad administrative rights to the app role.
- The runtime persists only demo-session identity and lifecycle; fictional delivery, registry and simulation state remain workspace-scoped in the browser.
- The owner-scheduled daily retention job deletes only sessions whose expiration is older than 24 hours. Active sessions are not eligible.
- Required deployment settings and migration sources live in [infra/vercel at the deployed commit](https://github.com/wilsonjr-create/WJ-LOGISTICS/tree/854888873e3da18006e17a800b2d0a0a04b97e74/infra/vercel). Credentials, tokens, private connection strings and administrative project identifiers are intentionally omitted here.

## Operating constraints

This deployment is a portfolio demonstration on free-tier infrastructure, not a commercial SLA. Provider quotas, cold starts, database availability and upstream map/weather service availability can affect it. The full local enterprise deployment, backup/recovery laboratory and local metrics infrastructure remain separate.

The Vite build reported a non-blocking warning for chunks larger than 500 kB; further code splitting is an optimization opportunity. Container packaging and successful smoke testing do not establish a new artifact-wide vulnerability scan. Runtime logs were inspected at release, but no external log drain or production Prometheus/Grafana stack was configured. The optional local Grafana security exception remains documented in the [local security baseline](../security/runtime-hardening-2026-12-17.md).

## Maintenance and release procedure

1. Review the deployment branch and preserve exact source revision provenance.
2. Run the appropriate Java and frontend quality gates; do not lower coverage or lint thresholds to force a release.
3. Build a protected preview with the dedicated database role and required server-only configuration.
4. Validate security, admission, current-session recovery, simulated workflow and browser compatibility.
5. Confirm firewall and retention configuration before public rollout; use the exact approved source revision for production.
6. Inspect the canonical public alias, browser workflow, persistence and runtime errors after deployment.
7. Reassess provider quotas, image security, and upstream service behavior periodically; retain a controlled rollback plan.

The original local release and its validation documents retain their historical status. The hosted demo is a deliberately narrower, separately verified deployment.

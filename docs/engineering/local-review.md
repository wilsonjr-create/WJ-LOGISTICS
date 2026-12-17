# WJ Logistics — Local evaluation and reproduction

This guide separates a source-level quality check from the integrated HTTPS Live Demo. The release was validated in an isolated Windows/Docker laboratory, not deployed to a permanent server. A fresh checkout does not include the original audited JARs, container images, TLS identity or the temporary local validation harness. The documented local image labels are not downloadable registry references.

## 1. Source checkout and prerequisites

Obtain authorized access to the repository. Check out the reviewed source commit if you are reproducing its historical state:

```powershell
git clone https://github.com/wilsonjr-create/WJ-LOGISTICS.git
cd WJ-LOGISTICS
git checkout --detach 26642914af23f984ecdefa86c58c66c2d3917a89
git status --short
java -version
node -v
npm.cmd -v
docker version
docker compose version
```

Use Java 25, Node 26.13.1, npm 11.20.0 and a running Docker engine capable of using Linux containers. Maven is supplied through the wrapper. The recorded release image platform is linux/amd64. Avoid assuming an ARM rebuild has the same artifact identity.

On Windows, use `npm.cmd` and `.\mvnw.cmd` to avoid PowerShell execution-policy failures. Linux/macOS equivalents are `npm` and `bash ./mvnw`. Stop if a command fails.

## 2. Reproduce source quality gates

From the checkout:

```powershell
cd backend
.\mvnw.cmd -B -ntp clean verify
cd ../frontend
npm.cmd ci --no-audit --no-fund
npm.cmd run check
```

The backend lifecycle includes tests with Testcontainers and JaCoCo gates. The frontend check runs type checking, ESLint, Prettier, Vitest with coverage and the standard build. The known hosted Prettier discrepancy affects the route JSON at this checkpoint; do not skip or disable that gate when recording a full pass. For focused diagnosis, the configured independent commands are:

```powershell
npm.cmd run typecheck
npm.cmd run lint
npm.cmd run format:check
npm.cmd run test:coverage
npm.cmd run build
npm.cmd run build -- --mode demo --outDir dist-demo
```

The demo entry is selected by Vite's demo mode. The resulting files must be served by the demo edge for real session and workspace APIs. A development server or a static preview alone does not reproduce the isolated backend.

## 3. Artifact selection

The [release notes](../releases/2026-12-17.md) identify exact image IDs and the [manifest](../releases/2026-12-17-validation.json) records file hashes. On the original validation machine, inspect the exact image IDs and compare them to the manifest before reuse. Example:

```powershell
docker image inspect --format '{{.Id}}' wjlogistics/demo-edge:s13a-20261217-171751
docker image inspect --format '{{.Id}}' wjlogistics/demo-server:s13a-20261217-171751
docker image inspect --format '{{.Id}}' wjlogistics/postgres:s13a-20261217-171751
```

If the images or built demo files are absent, rebuild from source with new development tags and run the appropriate tests, scans and integration checks. Do not pretend that newly built images are the previously audited artifacts.

The private Java images use module-specific Dockerfiles and the verified Maven outputs. The demo images use minimal build contexts:

| Build component | Context inputs |
| --- | --- |
| Demo server | `infra/demo/Dockerfile.demo`, `DemoServerMain.java`, verified Identity JAR named `identity-service.jar` |
| Demo edge | `infra/demo/Dockerfile.edge`, `DemoEdgeMain.java`, verified API Gateway JAR named `api-gateway.jar` |
| PostgreSQL | `infra/database/Dockerfile.postgres` |

Stage the inputs in fresh directories outside the checkout; the Dockerfiles expect the named JARs at the context root. The Maven JARs must correspond to the reviewed build and pass their tests. For each context use `docker build -f <Dockerfile> -t <new-local-tag> <context>`. Use a local Compose overlay to map new image tags explicitly, rather than retagging the S13A candidate.

## 4. Integrated demo topology and configuration

The local validation used these Compose files together:

- `compose.demo.yml`
- `compose.demo.maintenance.yml`
- `compose.demo.runtime.yml`
- `compose.demo.transit.yml`
- `compose.demo.edge.yml`
- `compose.demo.frontend.yml`

Provide environment variables in a protected local process or file; never commit values or print the resolved model with real credentials.

| Variable | Required value type |
| --- | --- |
| DEMO_DB_PASSWORD | Fresh demo DB owner password, independent of the other roles |
| WJ_DEMO_RUNTIME_SECRET_FILE | Secure file for restricted runtime role password |
| WJ_DEMO_MAINTENANCE_SECRET_FILE | Secure file for retention role password |
| WJ_DEMO_SERVER_IMAGE | Verified local demo server image |
| WJ_DEMO_EDGE_IMAGE | Verified local demo edge image |
| WJ_DEMO_EDGE_ORIGIN | Exact canonical HTTPS origin, e.g. `https://127.0.0.1:8443` for the local lab |
| WJ_DEMO_EDGE_TLS_IDENTITY_FILE | Local PKCS#12 identity with matching host/IP SAN |
| WJ_DEMO_EDGE_TLS_PASSWORD_FILE | Protected PKCS#12 password file |
| WJ_DEMO_EDGE_TLS_TRUST_FILE | Corresponding trusted PEM certificate for edge probe |
| WJ_DEMO_FRONTEND_DIST | Absolute path to the verified demo build directory |

The demo runtime requires 64 lowercase hexadecimal characters for its database secret. Generate separate values with a cryptographically secure generator. Provision TLS appropriately and restrict access to key and secret files. Never share an actual password or private key with a reviewer.

### Provisioning order (maintainer-assisted)

This is the recorded S14 integration procedure, not a single-command installer. It requires the reviewed migration helper, environment inputs and local relay.

1. Select a unique isolated Compose project and fresh volume. Merge the six files (plus a controlled image override only if rebuilding); validate that exactly the four demo services are present, image mappings are correct, both networks are internal and no host ports or privileged containers are added.
2. Start only `demo-db` and wait for PostgreSQL readiness. Verify that the new database is fresh. The demo runtime does not automatically run owner-level migrations.
3. Use `infra/demo/PrepareDemoDatabase.java` against the reviewed identity classes/dependencies. Compile under Java 25, then run its `migrate` mode on the demo data network using the owner credential supplied through stdin. Require two applied/validated Flyway migrations.
4. Execute `infra/demo/runtime-privileges.sql` as the demo owner with a securely supplied `app_password` psql variable, then `infra/demo/retention-privileges.sql` and configure the independent maintenance login. Do not grant the normal runtime the database owner role. Run the helper's `verify` mode with the restricted runtime credential to validate role and session persistence.
5. Start the remaining demo server, retention worker and edge. Check container health and the retention worker logs. The demo edge deliberately listens on loopback *inside its container*; simply publishing a Docker port is not the validated access method.
6. For S14, a local TCP byte relay through `docker exec` forwarded Windows loopback port 8443 to the edge's internal loopback port 8443. The HTTPS identity was validated, with the browser trusting only the generated certificate's public key for the lab. Access was `https://127.0.0.1:8443/demo` only while that relay was running. The relay and original isolated lab have since been stopped.
7. Run the walkthrough below. Close the relay when finished and stop only the named isolated project; retain or remove its new volume according to the local data retention decision. Never use broad container/volume prune or destructive commands against operational data.

Example Compose model invocation after the environment is configured:

```powershell
$demoFiles = @(
  '-f','compose.demo.yml',
  '-f','compose.demo.maintenance.yml',
  '-f','compose.demo.runtime.yml',
  '-f','compose.demo.transit.yml',
  '-f','compose.demo.edge.yml',
  '-f','compose.demo.frontend.yml'
)
$project = 'wj-demo-review'
# Use a unique project name, a protected environment, and verified image inputs.
docker compose -p $project @demoFiles config --quiet
docker compose -p $project @demoFiles up -d --no-build --pull never --wait demo-db
# STOP here until migrations, restricted-role provisioning and verification pass.
```

After provisioning, the equivalent `up -d --no-build --pull never --wait` without a service argument starts the four-service stack. This does not create a browser-accessible host listener on its own. Use a maintainer-assisted local HTTPS relay as described above; do not weaken transport or origin checks.

## 5. Demonstration acceptance walkthrough

A working preview must allow a visitor to:

- Start an isolated session using the Live Demo entry.
- Select one of the scenario deliveries and see matching driver, vehicle, cargo and route detail.
- Interact with the map, observe simulated truck movement, and dispatch an eligible planned delivery.
- Switch language and theme and navigate registries, driver analytics, history and analytics.
- Inspect the external weather widget (provider availability permitting).
- End the session, reject the revoked credential and clear workspace-specific browser state.

The original S14 browser run verified 80 layout cases and five interactions. Use those as acceptance categories, not as a claim that a newly assembled environment has passed.

## 6. Authenticated application and operations

The private stack uses `compose.microservices.yml`, `compose.https.yml` and `compose.monitoring.yml`. Follow the existing environment and TLS/JWT secret contracts, keep separate databases, and do not expose internal services. The [CI runbook](ci-release-runbook.md), [observability runbook](observability-runbook.md), [runtime baseline](../security/runtime-hardening-2026-12-17.md) and [recovery runbook](disaster-recovery-runbook.md) document the recorded operational checkpoints. The default profile excludes Grafana; the optional local-only profile is not public deployment approval.

## 7. What to share with a reviewer

The repository is private. Provide read access only if authorized, or share a sanitized portfolio case study and a recorded demonstration. A deploy-free portfolio should say **locally validated**, not advertise a live hosted URL. A stable, click-to-open local runner and public deployment are separate future tasks.

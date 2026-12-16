# WJ Logistics - Observability Engineering Runbook

## Status and scope

Validated on 2026-12-15 in the local Java 25 HTTPS integration environment.

Compose project: wj-java25-https-3534.

This checkpoint establishes operational monitoring, application health
checks, metric collection, alert evaluation and dashboard provisioning.

It does not constitute a production deployment certification.

## Architecture

| Component | Application port | Management port |
|---|---:|---:|
| API Gateway | 8080 (HTTPS) | 9091 |
| Identity Service | 8081 | 9091 |
| Operations Service | 8082 | 9091 |

Prometheus and Grafana collect and visualize Spring Boot Actuator and
Micrometer metrics.

- Prometheus: v3.13.7.
- Grafana: 13.4.0.
- PostgreSQL: 17.
- Java runtime: Eclipse Temurin 25 JRE.
- Internal monitoring subnet: 172.30.91.0/24.
- Gateway management address: 172.30.91.11.
- Identity management address: 172.30.91.12.
- Operations management address: 172.30.91.13.

## Network boundaries

Prometheus has no published host port.

The Grafana interface is published exclusively at:

    http://127.0.0.1:3001

The HTTPS gateway is published exclusively at:

    https://127.0.0.1:8080

The PostgreSQL databases and internal application services have no
published host ports in this integration environment.

The monitoring network is internal.

Five expected monitoring network members were verified:
the three applications, Prometheus and Grafana.

## Management endpoint security

The optional Spring monitoring profile exposes health and Prometheus
metrics on a dedicated management interface.

Management endpoint access is read-only.
Health details are not exposed.

The ordinary application ports must not expose monitoring metrics.

Observed unauthenticated responses:

| Component | Prometheus | Metrics |
|---|---:|---:|
| API Gateway | 404 | 404 |
| Identity Service | 401 | 401 |
| Operations Service | 401 | 401 |

The local gateway exposure probe did not validate the TLS certificate.
It established HTTP access-control behavior only.

## Application health checks

Each Java service packages a standalone ContainerHealthProbe class.

The Docker runtime remains non-root with user 10001:10001.

No curl, wget, additional runtime package or JDK is required
inside the application image.

The probe checks both:

- /actuator/health
- /actuator/health/readiness

Both responses must return HTTP 200 and the expected UP health status.

The probe rejects redirects, unsupported protocols, malformed bodies,
DOWN or UNKNOWN health statuses and duplicate status fields.

Both observed Actuator JSON field orders are supported.

The response contract is intentionally restricted to the known
status and optional groups structure. Changes to that structure
require corresponding regression tests.

Docker health check configuration:

- Interval: 30 seconds.
- Timeout: 15 seconds.
- Start period: 60 seconds.
- Retries: 3.
- Probe JVM maximum heap: 32 MiB.

Health checks are enabled through the monitoring Compose overlay.

A Docker unhealthy status does not itself restart a running process.
Operational recovery must follow the incident response procedure.

## Metrics

Prometheus scrape interval: 15 seconds.
Scrape timeout: 5 seconds.

Retention configuration: 15 days, with a configured 2 GB size limit.

Validated metric families:

- up
- jvm_memory_used_bytes
- jvm_threads_live_threads
- process_uptime_seconds
- http_server_requests_seconds_count
- http_server_requests_seconds_sum

All three application services emitted the expected JVM, process
and HTTP metrics.

These observations establish instrumentation functionality.
They are not a capacity benchmark or production SLO measurement.

## Alert rules

| Alert | Condition | Duration | Severity |
|---|---|---|---|
| WJServiceUnavailable | Application target unavailable | 1 minute | Critical |
| WJHighHttpErrorRate | HTTP 5xx rate above 5 percent | 3 minutes | Critical |
| WJHighHttpLatency | Mean HTTP latency above 500 ms | 3 minutes | Warning |
| WJHighJvmHeapUsage | Heap usage above 85 percent | 5 minutes | Warning |

HTTP error and latency rules include a minimum request-volume guard.

The JVM rule excludes heap pools with undefined maximum capacity.

Synthetic Prometheus rule tests cover firing behavior and the
configured pending durations.

Alert evaluation was verified against the running Prometheus server.

Alertmanager, notification delivery, escalation policies and external
incident integrations are not validated by this checkpoint.

## Grafana

Dashboard: WJ LOGISTICS | Operations & Observability.

Dashboard UID: wj-logistics-observability.
Datasource UID: wj-prometheus.
Datasource URL: http://prometheus:9090.

The provisioned dashboard contains 12 panels.

The Grafana datasource proxy successfully queried all four
Prometheus targets.

Individual panel rendering and external notification delivery
were not independently validated in this checkpoint.

## Local credentials

Grafana uses an external administrator password file under:

    %LOCALAPPDATA%\WJ-LOGISTICS\monitoring\grafana-admin-password.txt

The integration environment and TLS-related configuration remain under:

    %LOCALAPPDATA%\WJ-LOGISTICS\java25-https-3534

Never commit environment files, passwords, private keys,
authentication tokens or generated database archives.

Do not expose the Grafana interface directly to the public internet.

## Compose configuration and deployment

The integration project uses the following configuration layers:

1. compose.microservices.yml
2. compose.https.yml
3. External compose.integration.yml
4. compose.monitoring.yml
5. External versioned runtime overlay.

The verified application image tag is:

    java25-09d10c-20261215-231754

The runtime and rollback overlays are stored outside the repository.

Runtime overlay:

    compose.healthcheck-runtime-20261215-231754.yml

Rollback overlay:

    compose.healthcheck-rollback-20261215-231754.yml

These files are local release artifacts, not committed credentials
or portable production deployment manifests.

For existing stopped containers, prefer a controlled startup using
docker start rather than rebuilding or recreating the environment.

Start the identity and operations databases first.
Verify pg_isready before starting application services.

Start Prometheus and Grafana, then verify service health and targets.

For a controlled Compose deployment, prepare:

    $integration = Join-Path $env:LOCALAPPDATA "WJ-LOGISTICS\java25-https-3534"
    $env:WJ_GRAFANA_PASSWORD_FILE = Join-Path $env:LOCALAPPDATA "WJ-LOGISTICS\monitoring\grafana-admin-password.txt"

    $composeArgs = @(
        "-p", "wj-java25-https-3534",
        "--env-file", (Join-Path $integration "integration.env"),
        "-f", "compose.microservices.yml",
        "-f", "compose.https.yml",
        "-f", (Join-Path $integration "compose.integration.yml"),
        "-f", "compose.monitoring.yml"
    )

    $runtime = Join-Path $integration "compose.healthcheck-runtime-20261215-231754.yml"

Validate before any deployment:

    docker compose @composeArgs -f $runtime config --quiet

Recreate only the explicitly authorized application services:

    docker compose @composeArgs -f $runtime up -d --no-deps --no-build --pull never api-gateway identity-service operations-service

Do not use docker compose down -v, docker volume prune,
or other destructive cleanup commands as recovery procedures.

## Rollback

Previous application images were preserved with the local tag:

    rollback-09d10c-20261215-231754

The rollback overlay selects those previous images and disables
the new probe because the previous images do not contain it.

Use only after identifying a failed deployment:

    $rollback = Join-Path $integration "compose.healthcheck-rollback-20261215-231754.yml"

    docker compose @composeArgs -f $rollback config --quiet

    docker compose @composeArgs -f $rollback up -d --no-deps --no-build --pull never api-gateway identity-service operations-service

After rollback, verify database readiness, application health,
Prometheus target recovery and Grafana availability.

Rollback image availability was verified. An actual rollback
deployment was not exercised during the successful final rollout.

## Troubleshooting

### Missing health probe during Docker build

Verify Maven packaging completed and the compiled class exists.

The service-specific Docker ignore rules permit the application JAR
and the standalone health probe class.

Do not remove all Docker context exclusions.

### Application UP but probe reports UNHEALTHY

Inspect the management health response from the container network.

The Actuator response can serialize groups before status.
The regression suite covers both observed field orders.

Check HTTP status, management address, port and active profiles.

### Prometheus target DOWN

Check application container health and the internal monitoring network.

Verify the configured management address and port.
Inspect the last scrape error and application logs.

Do not publish the management interface as a troubleshooting shortcut.

### Grafana datasource unavailable

Verify Grafana and Prometheus share the internal monitoring network.

Confirm the provisioned datasource URL and query through Grafana.

Never print the administrator password or authorization header.

## Verification evidence

| Validation | Result |
|---|---|
| Prometheus synthetic alert assertions | 8/8 |
| Live alert rules | 4/4 |
| Java health probe regression tests | 36/36 |
| Positive image probes | 3/3 |
| Negative image probes | 3/3 |
| Healthy application containers | 3/3 |
| Healthy PostgreSQL containers | 2/2 |
| Protected containers unchanged during deployment | 4/4 |
| Management endpoint access checks | 6/6 |
| Live metric assertions | 19/19 |
| Grafana provisioned panels | 12/12 |
| Grafana datasource target query | 4/4 |
| Prometheus targets | 4/4 |

Local transcript filenames:

- WJ-PRODUCTION-09D9B-20261215-231246.txt
- WJ-PRODUCTION-09D10C4-20261215-232231.txt
- WJ-PRODUCTION-09D10C2-20261215-232505.txt
- WJ-PRODUCTION-09D11A-20261215-232822.txt
- WJ-PRODUCTION-09D11B-20261215-233106.txt

## Remaining operational work

- External alert notification delivery.
- Alert escalation and incident ownership.
- Production TLS and deployment environment verification.
- Production capacity and resource-limit validation.
- Long-term monitoring storage and backup requirements.
- Controlled rollback exercise.
- Release artifact immutability and production image promotion.
- Production SLO definitions and validation.

This checkpoint is verified in local integration only.

<div align="center">
  <img src="frontend/public/brand/wj-mark.svg" alt="WJ Logistics transport technology mark" width="128" />
  <h1>WJ Logistics</h1>
  <p><strong>Logistics Operations Platform &amp; Interactive Fleet Control Tower</strong></p>
  <p>Full-stack engineering portfolio · European road transport · Madrid, Spain</p>
  <p>
    <a href="https://wj-logistics-demo.vercel.app/"><img alt="Live demo" src="https://img.shields.io/badge/Live%20Demo-Explore-16865C?style=flat-square" /></a>
    <img alt="Java 25" src="https://img.shields.io/badge/Java-25-2D628C?style=flat-square" />
    <img alt="Spring Boot 4.2" src="https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?style=flat-square" />
    <img alt="React 19" src="https://img.shields.io/badge/React-19-087EA4?style=flat-square" />
    <img alt="TypeScript 6" src="https://img.shields.io/badge/TypeScript-6-3178C6?style=flat-square" />
    <img alt="PostgreSQL 17 local" src="https://img.shields.io/badge/PostgreSQL-17%20local-4169E1?style=flat-square" />
  </p>
  <p>
    <a href="https://wj-logistics-demo.vercel.app/"><strong>Explore Live Demo</strong></a> ·
    <a href="#product">Product</a> ·
    <a href="#architecture">Architecture</a> ·
    <a href="#engineering-evidence">Engineering evidence</a> ·
    <a href="#development">Development</a> ·
    <a href="#documentation">Documentation</a>
  </p>
</div>

![Operations control center in the deployed WJ Logistics demo, showing delivery metrics, fleet assignments, current weather and the Spanish road network](docs/media/operations-overview.jpg)

*Actual production demo screenshot, captured 17 December 2026 (Brazil time). All vehicles, identities and delivery records are fictional; road geometry and weather provider data are real.*

## Overview

WJ Logistics is a software engineering portfolio project that brings fleet coordination, delivery execution, driver management and operational analytics into a single transport operations workspace. It is designed around an independent fictional logistics company operating from Madrid.

The project demonstrates two deliberately separate systems: a Java/Spring Boot microservice platform validated in an isolated local environment, and an interactive public demo that reuses its original Java session and workspace components. The hosted demo is a real application, not a static mockup, and does not expose the private enterprise services.

**[Open the public application](https://wj-logistics-demo.vercel.app/)** — choose **Explore Live Demo** to enter a 30-minute isolated session without registration or a Vercel account.

## Product

| Workspace | What you can explore |
| --- | --- |
| Control tower | Delivery status, dispatch queue, distance, completion metrics, movement indicators and weather |
| Live tracking | Interactive Spanish road map, accelerated vehicle movement, route progress, driver cards and simulated operational notices |
| Deliveries & fleet | Search, status filters, route selection, dispatch and linked vehicle, driver and cargo details |
| Registries | Driver, truck and cargo management inside the fictional demo workspace |
| Driver analysis | Driver profiles, assigned vehicles, maintenance records, trip timelines and route maps |
| Delivery history | Completed journeys, date filters, sorting and supported report exports (CSV, Excel and PDF) |
| Analytics | Route-distance comparison, completion rate and operational performance |

The interface supports English, Spanish and Portuguese, responsive layouts, and light/dark themes. The scenario starts with four deliveries, four fictional drivers and four trucks; six Madrid routes are bundled for the simulation.

<details>
<summary><strong>View the driver analysis workspace</strong></summary>

![Driver analysis in the hosted demo with fictional portraits, assigned truck, recent maintenance and route detail](docs/media/driver-analysis.jpg)

</details>

### Data boundaries

| Data | Origin and meaning |
| --- | --- |
| Geography | OpenStreetMap tiles and bundled OSRM/FOSSGIS road geometry; car-based routes, not truck-certified navigation |
| Weather | Current conditions from Open-Meteo for 18 Spanish cities, refreshed every 15 minutes when available |
| Vehicles, drivers and journeys | Fictional, accelerated simulation, not live GPS, traffic predictions or actual transport activity |
| Session lifecycle | Java service and PostgreSQL persist session creation, expiration and revocation |
| Demo interaction state | Browser-scoped scenario and registry state; not a durable production operations database |

## Architecture

### Enterprise platform — locally validated

```mermaid
flowchart LR
    UI["React / TypeScript"] -->|"HTTPS"| GW["API Gateway"]
    GW --> ID["Identity Service"]
    GW --> OPS["Operations Service"]
    ID --> IDDB[("Identity PostgreSQL")]
    OPS --> OPDB[("Operations PostgreSQL")]
    PROM["Prometheus"] -.->|"Internal metrics"| GW
    PROM -.-> ID
    PROM -.-> OPS
    GRAF["Grafana — local profile"] -.-> PROM
```

The authenticated platform separates identity, operational business logic and data ownership. The independent local demo has its own edge, session service, database and retention worker. Docker Compose manages network and service isolation; monitoring endpoints are not public.

### Hosted demonstration — production deployment

```mermaid
flowchart LR
    V["Public visitor"] -->|"HTTPS"| WAF["Vercel edge / WAF"]
    WAF --> APP["Java 25 demo container"]
    APP --> UI["React / TypeScript assets"]
    APP --> API["Same-origin demo API"]
    API -->|"TLS / restricted JDBC role"| DB[("Supabase PostgreSQL")]
    RET["Database retention job"] --> DB
    V -.-> MAP["OpenStreetMap tiles"]
    V -.-> WX["Open-Meteo"]
```

| Environment | Runtime and scope |
| --- | --- |
| Local release | Full microservice platform and separately isolated demo; Docker Compose, PostgreSQL, Prometheus and optional local Grafana |
| Public demo | Vercel Hobby container with the original React interface and selected Java demo classes; dedicated Supabase PostgreSQL |
| Deployment source | [`deploy/vercel-demo` at 8548888](https://github.com/wilsonjr-create/WJ-LOGISTICS/tree/854888873e3da18006e17a800b2d0a0a04b97e74) (separate from the local release baseline) |

**The hosted application is intentionally not the complete enterprise microservice stack.** The trade-off keeps the demonstration accessible on free tiers while preserving the original security boundaries.

[Detailed system design and API contracts](docs/architecture/system-design.md) · [Hosted release record](docs/releases/2026-12-17-hosted-demo.md)

## Technology stack

| Layer | Technologies |
| --- | --- |
| Backend | Java 25 · Spring Boot 4.2.0 · Spring Security · Spring WebFlux · Maven |
| Frontend | React 19.3.1 · TypeScript 6.0.3 · Vite 8.4.1 · Tailwind CSS 4.3.5 · Leaflet |
| Persistence | PostgreSQL 17 (local) · Flyway · JDBC · HikariCP · Supabase (hosted demo) |
| Testing | JUnit · Testcontainers · JaCoCo · Vitest · Testing Library · Playwright |
| DevOps | Docker · Docker Compose · GitHub Actions · Vercel container runtime |
| Observability | Actuator · Micrometer · Prometheus · Grafana (optional, local only) |

## Engineering evidence

The figures below belong to the **17 December 2026 local release validation** and its exact audited artifacts, not to an invented hosted SLA or a live test badge.

| Quality gate | Recorded result |
| --- | ---: |
| Backend automated tests | 1,648 passed |
| Frontend automated tests | 471 passed across 50 files |
| **Total automated tests** | **2,119 passed** |
| Runtime image scans (Critical/High filter) | 7/7 passed |
| Responsive browser audit | 80 layout cases + 5 interactions passed |
| Prometheus integration | 4/4 targets UP · 4/4 alert rules healthy |
| Built frontend integrity | 23 demo files + 17 production files matched their manifest |

[Local release evidence](docs/releases/2026-12-17.md) · [Machine-readable validation manifest](docs/releases/2026-12-17-validation.json)

**Hosted release verification:** Vercel completed the full frontend quality pipeline and demo build; Maven packaged the selected Java modules, and the non-root container started using a restricted database role. Browser verification confirmed anonymous public entry, direct demo admission, persisted session identity after reload, populated operational data, theme changes and weather rotation. A new session was observed in PostgreSQL. Preview security testing returned HTTP 403 for the first ten invalid requests and HTTP 429 for the next two, confirming the edge rate limit.

**CI transparency:** the historical GitHub Actions run ([50154086290](https://github.com/wilsonjr-create/WJ-LOGISTICS/actions/runs/50154086290)) passed backend and observability jobs but stopped the original frontend job at a Prettier check on `madridRoadRoutes.json`. The hosted deployment branch corrected the formatting and passed its Vercel frontend `check`; this is not a claim that the original GitHub Actions workflow is green.

## Security and operational design

- JWT access and refresh lifecycle, server-side authorization and CSRF protection in the authenticated platform.
- Short-lived, independent demo credentials and secure HTTP-only cookies; session revocation is irreversible.
- Same-origin session writes and explicit demo route/method allowlists.
- Dedicated hosted database schema, least-privilege app role, row-level security and certificate/hostname verification for PostgreSQL.
- Public WAF rate limit: 10 session creation requests per IP per 60-second fixed window; excess requests return HTTP 429.
- Scheduled cleanup restricted to demo sessions expired for more than 24 hours.
- Non-root image runtime, secured configuration and separation of application, data and monitoring networks in the local topology.

Security results are scoped to the recorded checks and artifacts. The optional local Grafana image has a documented security exception and is excluded from the default release, not approved for public deployment.

[Runtime security baseline](docs/security/runtime-hardening-2026-12-17.md) · [Hosted deployment controls](docs/releases/2026-12-17-hosted-demo.md)

## Development

### Prerequisites

- Eclipse Temurin Java 25
- Node.js `26.13.1` and npm `11.20.0`
- Docker with Compose (running for Testcontainers integration tests)
- Authorized access to this private repository

```bash
git clone https://github.com/wilsonjr-create/WJ-LOGISTICS.git
cd WJ-LOGISTICS
```

### Frontend

```bash
cd frontend
npm ci --no-audit --no-fund
npm run dev
```

The local Vite server uses `http://localhost:5173`. It does not provide the Java demo API or an authenticated integration by itself.

### Backend & quality gates

From the repository root:

```bash
(cd backend && bash ./mvnw -B -ntp clean verify)
(cd frontend && npm ci --no-audit --no-fund && npm run check)
```

On Windows PowerShell:

```powershell
Set-Location backend
.\mvnw.cmd -B -ntp clean verify
Set-Location ../frontend
npm.cmd ci --no-audit --no-fund
npm.cmd run check
```

Build the dedicated demo frontend with `npm run build -- --mode demo` from `frontend/`. Use the Windows `npm.cmd` equivalent if PowerShell restricts scripts.

The original release image tags are local audited labels, not published registry artifacts. Rebuilding requires fresh verified images, secret provisioning and integration validation. Consult the release documentation rather than running a generic Compose command against existing data. The public demo remains the fastest evaluation path.

## Repository structure

```text
WJ-LOGISTICS/
├── backend/
│   ├── api-gateway/
│   ├── identity-service/
│   └── operations-service/
├── frontend/                React application, enterprise dashboard and demo
├── infra/
│   ├── database/            PostgreSQL runtime recipe
│   ├── demo/                Isolated local demo infrastructure
│   └── monitoring/          Prometheus and local Grafana
├── docs/                    Architecture, release evidence and runbooks
├── .github/workflows/       CI quality gates
├── compose.microservices.yml
├── compose.https.yml
├── compose.monitoring.yml
├── compose.demo.yml
└── README.md
```

The cloud-only Dockerfile, Java launcher and dedicated PostgreSQL provisioning are available on the [deployment branch](https://github.com/wilsonjr-create/WJ-LOGISTICS/tree/deploy/vercel-demo/infra/vercel).

## Documentation

| Document | Focus |
| --- | --- |
| [System design](docs/architecture/system-design.md) | Component boundaries, domain model, HTTP contracts and trade-offs |
| [Hosted demo release](docs/releases/2026-12-17-hosted-demo.md) | Production source, verification, deployment and known limitations |
| [Local release record](docs/releases/2026-12-17.md) | Exact audited artifacts and integration evidence |
| [Validation manifest](docs/releases/2026-12-17-validation.json) | Machine-readable release provenance |
| [Runtime security](docs/security/runtime-hardening-2026-12-17.md) | Threat boundaries, scanned images and documented exceptions |
| [CI and release engineering](docs/engineering/ci-release-runbook.md) | Quality gate and build contracts |
| [Observability runbook](docs/engineering/observability-runbook.md) | Internal monitoring and alerts |
| [Disaster recovery runbook](docs/engineering/disaster-recovery-runbook.md) | Independently tested local backup and restore |

Historical documents retain their original checkpoints; the hosted release record supplements them rather than rewriting their evidence.

## About

Designed and developed by **Wilson da Silva Wanderley Junior** as a software engineering portfolio project.

[GitHub profile](https://github.com/wilsonjr-create) · [Explore the live demo](https://wj-logistics-demo.vercel.app/)

Geospatial attribution: © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright); bundled road geometry via [OSRM / FOSSGIS](https://routing.openstreetmap.de/about.html). Current conditions: [Open-Meteo](https://open-meteo.com/). Brand, operational records and portraits depict a fictional business. This application is not a commercial transport provider, a live tracking service or a service-level guarantee.

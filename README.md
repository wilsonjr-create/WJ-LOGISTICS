# WJ Logistics

**An enterprise-style logistics operations platform and interactive fleet control tower.**

WJ Logistics is a full-stack engineering portfolio project by Wilson da Silva Wanderley Junior. It combines a Java microservice architecture with an isolated browser demonstration of a distribution network based in Madrid, Spain. The product is designed to make deliveries, fleet assignments, cargo, operational performance and exception handling easy to review in one workspace.

> **Release status — December 17, 2026:** source published to the private GitHub repository; local release validation S13A/S14/S15 passed. There is no publicly hosted application or published container release. The first hosted CI run passed backend and observability but stopped at a frontend formatting check. See the [validation matrix](docs/engineering/validation-matrix.md).

## Product overview

The isolated Live Demo offers a multilingual, responsive control center with light and dark themes.

| Workspace | Capabilities |
| --- | --- |
| Overview | Delivery states, dispatch queue, distance and completion metrics, operational charts, weather for Spanish cities |
| Tracking | Interactive road map, animated vehicles, route selection, progress, estimated travel time and simulated driver alerts |
| Deliveries and fleet | Searchable deliveries, dispatch controls, vehicle assignment, driver and cargo details |
| Registries | Driver, truck and cargo records scoped to the demonstration workspace |
| Driver analysis | Fictional identities, assigned equipment, simulated trips and maintenance details |
| History and analytics | Completed delivery history, filters, operational metrics and supported CSV, Excel and PDF export |

**Data boundaries.** Geographic road geometry is real; trucks, drivers, cargo, progress and travel estimates are simulated. Weather is retrieved from Open-Meteo when available. Maps depend on OpenStreetMap tiles, with bundled road geometry sourced through OSRM/FOSSGIS. The demonstration is not a GPS tracking service, a source of traffic advice or a production logistics operation.

## Architecture

The authenticated application and Live Demo deliberately have separate trust boundaries.

```mermaid
flowchart LR
    subgraph Private["Authenticated application"]
        UI["React application"] --> GW["HTTPS API gateway"]
        GW --> ID["Identity service"]
        GW --> OP["Operations service"]
        ID --> IDDB[("Identity PostgreSQL")]
        OP --> OPDB[("Operations PostgreSQL")]
        PM["Prometheus"] -.-> GW
        PM -.-> ID
        PM -.-> OP
        GF["Grafana: local profile only"] -.-> PM
    end
    subgraph Demo["Isolated Live Demo"]
        B["Browser / demo React build"] --> EDGE["Standalone HTTPS demo edge"]
        EDGE --> DS["Demo session server"]
        DS --> DDB[("Demo PostgreSQL")]
        RET["Retention worker"] --> DDB
    end
    B -.-> EXT["Map tiles / weather provider"]
```

The private gateway does not register the demo router. The demo edge serves the browser build and restricts API routes to the session and fictional workspace. No database or management endpoint is intended for public access.

[Read the architecture and API contracts](docs/architecture/system-design.md).

## Technology stack

| Area | Technologies |
| --- | --- |
| Backend | Java 25, Spring Boot 4.2, Spring Security, Maven, JUnit, JaCoCo, Testcontainers |
| Frontend | React 19, TypeScript 6, Vite 8, Tailwind CSS 4, Leaflet, Vitest, Playwright |
| Data | PostgreSQL 17, Flyway, JDBC, HikariCP |
| Infrastructure | Docker, Docker Compose, non-root Java images, separate networks and volumes |
| Observability & delivery | Spring Actuator, Micrometer, Prometheus, optional local Grafana, GitHub Actions |

## Engineering evidence

| Verification | Recorded result |
| --- | --- |
| Local automated backend tests | 1,648 passed; coverage gates passed |
| Local automated frontend tests | 471 passed in 50 files |
| Audited default runtime images | 7/7 passed the recorded Critical/High Docker Scout filter |
| Final demo browser validation | 80 layout cases and 5 interaction checks |
| Local integrated monitoring | 4/4 scrape targets UP; 4/4 alert rules healthy |
| Database recovery exercise (earlier checkpoint) | 10 application/migration tables, 40 laboratory records, 6 further isolated restore exercises |

The local evidence is point-in-time, tied to exact artifacts, and distinct from the hosted CI result. Grafana remains excluded from the default release because residual findings were recorded. No security scan establishes the absence of all vulnerabilities.

## Development and evaluation

**Prerequisites:** Java 25 (Temurin), Docker with Compose, Node 26.13.1 and npm 11.20.0. A reviewer needs repository access to clone. There is not yet a turnkey public demo or a published audited image registry.

From an authorized checkout, run the backend verification on Windows:

```powershell
cd backend
.\mvnw.cmd -B -ntp clean verify
cd ..
```

And the frontend checks on Windows:

```powershell
cd frontend
npm.cmd ci --no-audit --no-fund
npm.cmd run check
npm.cmd run build -- --mode demo --outDir dist-demo
cd ..
```

On Linux/macOS, use `bash ./mvnw` and `npm` instead. Docker must be running for backend integration tests. The recorded hosted CI currently identifies a formatting-only blocker before the frontend test/coverage/build stages; see the validation matrix rather than bypassing the gate. A Vite development server alone does not implement the demo session API.

[Local review and reproduction guide](docs/engineering/local-review.md) explains the build inputs, isolated database provisioning and HTTPS demo startup procedure.

## Documentation

| Document | Purpose |
| --- | --- |
| [Architecture and contracts](docs/architecture/system-design.md) | Components, domain boundaries, data, HTTP and security |
| [Engineering validation](docs/engineering/validation-matrix.md) | Release evidence, CI status and acceptance criteria |
| [Local review and reproduction](docs/engineering/local-review.md) | Build commands, artifact provenance and safe demonstration procedure |
| [Portfolio case study](docs/portfolio/case-study.md) | Professional summary for interviews and technical review |
| [Release notes](docs/releases/2026-12-17.md) / [machine-readable evidence](docs/releases/2026-12-17-validation.json) | Exact S13A and S14 release record |
| [Runtime security](docs/security/runtime-hardening-2026-12-17.md) | Current recorded hardening baseline and Grafana exception |
| [Engineering runbooks](docs/engineering/) | Historic CI, observability, recovery, performance and supply-chain checkpoints |

Historical runbooks retain their original dates, versions and measured results. Use the December 17 release record for the newer validated runtime mapping.

## Review scope and next milestones

- Resolve the hosted CI formatting failure and confirm a complete clean run.
- Assemble a reviewable, credential-free demonstration package from verified artifacts.
- If authorized, audit the repository and history for secrets and licensing before changing its visibility.
- Separately approve public hosting, image distribution, monitoring, backups, abuse controls and rollback; revalidate in that environment.

The release is a locally validated engineering portfolio system, not a public production service, SLA commitment or claim of commercial logistics operations.

# WJ Logistics — System Design

This document explains the boundaries of the local enterprise release and the hosted demonstration. The source baseline is `26642914af23f984ecdefa86c58c66c2d3917a89`; the first hosted production demo uses `854888873e3da18006e17a800b2d0a0a04b97e74`.

[Project overview](../../README.md) · [Local release evidence](../releases/2026-12-17.md) · [Hosted release](../releases/2026-12-17-hosted-demo.md)

## 1. Design intent

A transport control tower combines dispatch, fleet resources, delivery progress and reporting without collapsing trust and persistence boundaries. WJ Logistics separates the authenticated application from a short-lived fictional demonstration so a public visitor does not require access to actual enterprise identities or operational records.

## 2. Runtime contexts

| Component | Responsibility | Dependency |
| --- | --- | --- |
| React application | Institutional site, authentication UI and operational workspace | Private gateway |
| API Gateway | Private application routing and coordinated security | Identity and operations services |
| Identity Service | Authentication, CSRF and access/refresh lifecycle | Identity PostgreSQL |
| Operations Service | Vehicles, drivers, customers, cargo, dispatches and analytics | Operations PostgreSQL |
| Local demo edge | Separate HTTPS entry, frontend media and scoped demo routing | Local demo session server |
| Demo session service | Admission, workspace identity, expiry and revocation | Restricted demo PostgreSQL role |
| Local retention worker | Remove eligible expired demo sessions | Separate maintenance role |
| Prometheus | Internal application metrics and alert evaluation | Actuator/Micrometer |
| Grafana | Optional authenticated local visualization | Prometheus |
| Cloud demo launcher | Serves React and exposes only demo routes | Dedicated Supabase PostgreSQL |

### Authenticated environment

```mermaid
flowchart TB
    B["Authenticated client"] -->|"HTTPS"| G["API Gateway"]
    G --> I["Identity Service"]
    G --> O["Operations Service"]
    I --> D1[("Identity database")]
    O --> D2[("Operations database")]
    P["Internal Prometheus"] -.-> G
    P -.-> I
    P -.-> O
    F["Local-only Grafana"] -.-> P
```

Each enterprise service has its own responsibilities and database. Compose overlays introduce separate application, data and monitoring networks. The validated HTTPS profile uses a loopback-bound gateway; Prometheus is internal and optional Grafana is loopback-only.

### Public demo

```mermaid
sequenceDiagram
    actor Visitor
    participant Edge as Vercel HTTPS / WAF
    participant App as Java demo runtime
    participant DB as Supabase PostgreSQL
    Visitor->>Edge: Open landing page / demo
    Edge->>App: Serve React assets
    Visitor->>Edge: GET current session
    Edge->>App: Same-origin read
    App-->>Visitor: Existing session or unauthorized
    Visitor->>Edge: POST session (when needed)
    Edge->>App: Apply session rate limit
    App->>DB: Create restricted 30-minute session
    App-->>Visitor: HTTP-only cookie and metadata
    Visitor->>App: Read authorized workspace via HTTPS edge
    App->>DB: Validate session and revocation state
    App-->>Visitor: Fictional delivery scenario
```

The Vercel adapter combines original demo Java classes into one HTTP container and serves the React build through the same origin. It does not bootstrap the private authenticated application or publish its management endpoints. The database scheduler handles hosted demo retention independently of the app role.

## 3. Domain model and persistence

| Boundary | Main concepts |
| --- | --- |
| Identity | Users, refresh-token families, refresh tokens |
| Operations | Customers, drivers, vehicles, cargo orders, dispatches |
| Demo database | Workspace identity, credential digest, issuance, expiry and revocation |
| Demo browser | Route simulation, fictional registry records, assignment state, operational history and presentation |

The demo server returns a fictional scenario scoped to a valid workspace. The browser simulates vehicle position and distance-based progress. Browser-local state is distinct from the server-persisted session lifecycle: the hosted database is not a production shipment, telemetry or registry store.

The bundled Madrid routes lead to Valencia, Zaragoza, Córdoba, Pamplona, Burgos and Granada. The initial workspace has four deliveries. Road geometry is car-based, sourced through OSRM/FOSSGIS from OpenStreetMap. The map depends on external tiles; weather depends on Open-Meteo current conditions for 18 cities and the 15-minute refresh cadence. These readings and the fictional vehicle simulation must not be used as actual dispatch or road-safety advice.

## 4. HTTP contracts

Representative authenticated API families (see source controllers for exact contracts):

| Family | Responsibility |
| --- | --- |
| `/api/v1/auth` | Auth, CSRF, refresh and logout |
| `/api/v1/vehicles` | Vehicle records, mileage/trip/maintenance transitions |
| `/api/v1/drivers` | Driver records and status |
| `/api/v1/customers` | Customer records and status |
| `/api/v1/cargo` | Cargo records and status |
| `/api/v1/dispatches` | Dispatch lifecycle |
| `GET /api/v1/analytics/operations` | Operational analytics |

The independently routed demo API exposes:

| Method | Path | Responsibility |
| --- | --- | --- |
| POST | `/api/demo/v1/session` | Admit a demo session |
| GET | `/api/demo/v1/session` | Read the current authorized session |
| DELETE | `/api/demo/v1/session` | Revoke current session |
| GET | `/api/demo/v1/workspace` | Read authorized fictional workspace overview |
| GET | `/api/demo/v1/workspace/deliveries/{uuid}` | Read a delivery scoped to that workspace |

The Java demo router uses exact paths, rejects unexpected query strings, and validates authorized session state. Browser admission and revocation enforce configured HTTPS origin and the designated request header. The demo cookie and lifecycle are limited to 30 minutes.

## 5. Security and failure modes

- The authenticated application and public demo have separate credentials and trust boundaries.
- Java runtime images run as a non-root user; local release hardening uses isolated networks and bounded resources.
- The hosted data source verifies certificate and hostname, checks runtime identity and grants before opening the HTTP listener, and uses a dedicated schema with row-level security.
- The app role cannot delete session records or administer the schema; retention is an owner-scheduled database task limited to sessions expired for more than 24 hours.
- Vercel WAF rate-limits only session-creation POSTs: 10 per IP per 60-second fixed window, returning 429 above the threshold. This limits abuse; shared IPs and distributed requests remain operational considerations.
- Explicit unavailable or stale weather states avoid silently fabricating current observations. Simulated journey estimates do not reflect live traffic or truck restrictions.
- Free-tier hosting, upstream data sources, database pool capacity and cold starts impose availability and latency limits.

## 6. Engineering decisions and trade-offs

| Decision | Benefit | Trade-off |
| --- | --- | --- |
| Separate identity and operations services | Clear ownership and access boundaries | More deployment and network complexity |
| Separate demo from authenticated APIs | No account or private data needed for portfolio review | Separate build and integration surfaces |
| Server-side session with browser-local simulation | Persistent lifecycle, lightweight realistic interactions | Fictional operational changes are not fully durable |
| Bundled road geometry | Predictable scenario without per-trip route calls | Geometry is time-bound, car-based and not live navigation |
| Single hosted Java demo container | Fits a constrained public-demo deployment | Not equivalent to full private stack, no distributed observability |
| Artifact-specific release validation | Reviewable, reproducible evidence | Every rebuild needs fresh checks and scans |

## 7. Source and further reading

- [Backend Maven reactor](../../backend/pom.xml)
- [Frontend dependency and script manifest](../../frontend/package.json)
- [Demo UI modules](../../frontend/src/features/demo/)
- [Local demo infrastructure](../../infra/demo/)
- [Enterprise Compose](../../compose.microservices.yml) · [HTTPS](../../compose.https.yml) · [Monitoring](../../compose.monitoring.yml)
- [Cloud demo source at the deployed commit](https://github.com/wilsonjr-create/WJ-LOGISTICS/tree/854888873e3da18006e17a800b2d0a0a04b97e74/infra/vercel)
- [Runtime security baseline](../security/runtime-hardening-2026-12-17.md)
- [Local recovery runbook](../engineering/disaster-recovery-runbook.md)

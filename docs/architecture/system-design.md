# WJ Logistics — System design and contracts

**Baseline:** validated release candidate, 2026-12-17, source commit `26642914af23f984ecdefa86c58c66c2d3917a89`.

## 1. Design intent

A logistics control tower must consolidate operational decisions without collapsing security and persistence boundaries. WJ Logistics separates the authenticated application from a short-lived, fictional demonstration. A reviewer can examine authentic application engineering without being granted access to private operational data.

## 2. Components and ownership

| Component | Responsibility | State / dependencies |
| --- | --- | --- |
| React application | Institutional site, login, operational UI, language and theme handling | API gateway |
| API gateway | HTTPS entry, security and routing to private application services | Identity and operations |
| Identity service | Authentication, CSRF, JWT-related access and refresh-token lifecycle | Dedicated PostgreSQL |
| Operations service | Fleet vehicles, drivers, customers, cargo, dispatches and operations analytics | Dedicated PostgreSQL |
| Demo React build | Dashboard, maps, browser-scoped fictional registries, trip simulation and reports | Same-origin demo edge; external map/weather services |
| Demo edge | Standalone HTTPS reactive router, frontend assets, session admission and workspace delivery reads | Demo session server |
| Demo session server | Session authorization and revocation, bounded session capacity | Dedicated demo PostgreSQL, restricted runtime role |
| Demo retention worker | Periodic cleanup of eligible expired sessions | Separate maintenance role |
| Prometheus | Internal scraping and alert evaluation | Private application management endpoints |
| Grafana | Optional authenticated local dashboard | Prometheus; local-observability profile only |

### Authenticated application

```mermaid
flowchart TB
    C["Authenticated client"] -->|"HTTPS"| G["API gateway"]
    G --> I["Identity"]
    G --> O["Operations"]
    I --> DB1[("Identity database")]
    O --> DB2[("Operations database")]
    M["Internal Prometheus"] -. "management metrics" .-> G
    M -.-> I
    M -.-> O
```

The private service containers use separate application/data networks. Monitoring is an independent internal network. The local HTTPS overlay binds the gateway to loopback. The monitoring overlay keeps Prometheus unpublished and Grafana loopback-only when explicitly enabled.

### Isolated demonstration

```mermaid
flowchart LR
    U["Browser"] -->|"HTTPS / same origin"| E["Demo edge"]
    E -->|"Demo session only"| S["Demo server"]
    S -->|"Restricted JDBC role"| D[("Demo PostgreSQL")]
    R["Retention scheduler"] -->|"Maintenance role"| D
    U -.->|"Map tiles and weather"| X["External providers"]
```

The demo server joins the transit and data networks; the demo edge is restricted to the transit network. The maintenance worker and database are on the data network. The S14 laboratory intentionally used a local byte relay to reach the edge's loopback listener and published no Docker host ports. It did not expose the authenticated application, database or monitoring service.

## 3. Domain model and persistence

The authenticated services persist their own entities. Flyway owns schema migrations; the demo lifecycle is independently migrated and provisioned.

| Boundary | Main records / concepts |
| --- | --- |
| Identity | Users, refresh-token families, refresh tokens |
| Operations | Customers, drivers, vehicles, cargo orders, dispatches |
| Demo | Workspace identity, credential digest, issuance, expiration and irreversible revocation |

A demo scenario returns fictional routes and delivery references scoped to a valid workspace. The UI derives vehicle motion, travel progress, charts and reports from the simulation, not from live GPS hardware. Demo registries use browser session storage scoped to workspace identity. They are not production CRUD records in the operations database. The demo database persists session lifecycle; do not imply every interaction or simulated trip is written to PostgreSQL.

The six bundled Madrid road routes lead to Valencia, Zaragoza, Córdoba, Pamplona, Burgos and Granada. A session provides four scenario deliveries in the validated demo. Real road geometry is sourced through OSRM/FOSSGIS (car-based routing geometry); the simulated speed and ETA are not traffic forecasts. The map tiles come from OpenStreetMap; the weather module queries current conditions for 18 Spanish cities through Open-Meteo and refreshes on a 15-minute interval, with unavailable/stale readings represented explicitly.

## 4. HTTP contracts

This is a route index for architectural review, not a replacement for controller definitions or a generated OpenAPI contract. Authenticated APIs require the appropriate existing security context.

| Route family | Representative methods / responsibilities |
| --- | --- |
| `/api/v1/auth` | Authentication, CSRF, refresh and logout |
| `/api/v1/vehicles` | List/create/get, count, mileage, trip and maintenance transitions |
| `/api/v1/drivers` | List/create/get and status updates |
| `/api/v1/customers` | List/create/get and status updates |
| `/api/v1/cargo` | List/create/get and status updates |
| `/api/v1/dispatches` | List/create/get, start, complete and cancel |
| `GET /api/v1/analytics/operations` | Operations analytics |

Standalone browser demo:

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/api/demo/v1/session` | Admit a demo session |
| GET | `/api/demo/v1/session` | Inspect the current authorized session |
| DELETE | `/api/demo/v1/session` | Revoke session |
| GET | `/api/demo/v1/workspace` | Read fictional workspace overview |
| GET | `/api/demo/v1/workspace/deliveries/{uuid}` | Read a delivery belonging to the authorized workspace |

Boundaries include same-origin checks, explicit method allowlists, secure HTTP-only host cookies, and peer admission rate limiting. Browser writes to the demo session require the configured HTTPS origin and the designated request header. The cookie maximum age is 30 minutes. The private gateway deliberately excludes the standalone demo router.

## 5. Controls and failure behavior

- Source-built runtime artifacts are non-root; demo runtime uses read-only filesystems, dropped capabilities and bounded compute.
- Independently configured PostgreSQL credentials distinguish owner/migration, runtime, and retention roles. Runtime validates its database identity and least-privilege grants instead of silently accepting owner access.
- The recorded demo retention job removes eligible sessions expired for more than 24 hours and preserves more recently expired sessions.
- The gateway and internal services expose health and readiness checks; internal metrics are scraped separately from business requests.
- Browser UI distinguishes simulation from real external information and handles failed/stale weather requests; maps depend on network and provider availability.
- Public deployment must separately validate reverse-proxy trust, rate limiting, certificate lifecycle, safe credentials, backups, egress and provider terms. Do not weaken origin or DB-role checks to get a link working.

## 6. Technology choices / trade-offs

| Decision | Benefit | Cost / limitation |
| --- | --- | --- |
| Separate services and databases | Clear identity and operations responsibilities | More orchestration and network failure modes |
| Independent demo | Safe exploration without a private account | Two distinct runtime and frontend paths to validate |
| Bundled road geometry | Stable scenario geometry, independent of per-trip routing requests | Road data can age; not truck-certified or live traffic routing |
| Server sessions with browser workspace state | Strong lifecycle controls plus an interactive lightweight demo | UI demo state is not a durable operational data model |
| Pinned images and audit evidence | Reviewable runtime provenance | Base/package updates require fresh scans and integration validation |

## 7. Source map

- [Backend Maven reactor](../../backend/pom.xml)
- [Frontend manifest](../../frontend/package.json)
- [Demo UI modules](../../frontend/src/features/demo/)
- [Demo infrastructure and provisioner](../../infra/demo/)
- [Microservice, HTTPS and monitoring composition](../../compose.microservices.yml)
- [Demo database model](../../compose.demo.yml)
- [Runtime security baseline](../security/runtime-hardening-2026-12-17.md)
- [Validation matrix](../engineering/validation-matrix.md)

Do not interpret local isolation as production certification. No hosted deployment, real fleet telemetry, load SLO or incident-response SLA has been established.

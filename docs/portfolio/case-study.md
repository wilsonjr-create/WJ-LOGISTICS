# WJ Logistics — Engineering case study

**Author:** Wilson da Silva Wanderley Junior
**Focus:** Full-stack development, backend architecture, security and platform engineering
**Checkpoint:** December 17, 2026

## Problem

Logistics operators need a single view of deliveries, drivers, vehicles, cargo and route progress. A software portfolio should also demonstrate the system behind the UI: consistent domain boundaries, authentication, persistence, operational signals and reproducible verification.

## Solution

WJ Logistics combines an authenticated Java application with a separate, short-lived Live Demo. The responsive React dashboard illustrates operations from Madrid over real Spanish road geometry; the independent demo runtime protects the private application and persists the lifecycle of demo sessions.

The interface supports a fleet map, dispatch controls, delivery progress, fictional driver/equipment/cargo records, driver analysis, history, export, operational charts, weather and multilingual light/dark views. All transport and telemetry scenarios are simulations. Weather is external current-condition data when available, not a fabricated reading.

## Engineering contribution

- Implemented a Java 25 / Spring Boot microservice backend with gateway, identity and operations boundaries.
- Designed the React / TypeScript control tower and real-road tracking simulation without coupling it to private operational state.
- Established separate PostgreSQL data boundaries, Flyway migrations and controlled demo lifecycle/retention roles.
- Added automated testing, coverage gates, artifact integrity checks, non-root container builds, vulnerability review and isolated integration tests.
- Implemented internal monitoring, alerts and recovery verification; captured operational runbooks and repeatable release evidence.

## Quantified outcomes (local validation)

| Measure | Result |
| --- | ---: |
| Automated tests | 2,119 (1,648 backend + 471 frontend) |
| Runtime image scans | 7/7 passed the recorded Critical/High filter |
| Browser layout cases | 80/80 |
| Verified interactions | 5/5 |
| Prometheus targets / rules | 4/4 / 4/4 |
| Demo/prod artifact files checked | 23/17 |

The first GitHub-hosted CI run passed backend and observability and stopped on one route JSON formatting file. Public deployment and container registry publication were not performed. All metrics refer to the documented laboratory and commit, not production traffic, operational KPIs or an independent security certification.

## Interview walkthrough

A useful five-minute walkthrough:

1. Explain why the enterprise application and demonstration use separate trust boundaries.
2. Show a fictional dispatch and route progress on the Spain map, then inspect its assigned driver, vehicle and cargo.
3. Describe how short-lived same-origin browser sessions are issued and revoked, and why the runtime uses a restricted PostgreSQL role.
4. Trace a private operation through gateway, service and database, and demonstrate the monitoring architecture.
5. Present release evidence, hosted CI discrepancy, Grafana exception, deployment constraints and the next controlled engineering steps.

Technical evidence: [system design](../architecture/system-design.md), [validation matrix](../engineering/validation-matrix.md), [release notes](../releases/2026-12-17.md), [local review](../engineering/local-review.md).

## Availability

This is a locally validated engineering portfolio project. The source repository is currently private; invite an authorized reviewer or share a sanitized case-study PDF and a recorded demo. Hosting was intentionally deferred. Do not advertise a live URL until the public deployment has been independently verified.

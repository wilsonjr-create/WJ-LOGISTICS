# WJ Logistics - Operational Pilot Checkpoint

Date: 2026-12-15
Baseline implementation commit: 4b37e5d
Status: Locally validated operational pilot

## Architecture

- Java 25 and Spring Boot microservices.
- Identity Service, Operations Service and API Gateway.
- React and TypeScript frontend.
- PostgreSQL persistence and Flyway migrations.
- Docker-based local integration environment.
- HTTPS authentication and authorization boundaries.
- English, Portuguese and Spanish operational interfaces.

## Delivered capabilities

- Authenticated operations control center.
- Fleet registration and lifecycle management.
- Driver registration and license management.
- Customer and cargo management.
- Transactional dispatch planning, start, completion and cancellation.
- Resource reservation and conflict protection.
- Operational analytics derived from persisted records.
- Daily delivery history and fleet allocation indicators.
- Consistent reservation presentation across resource directories.
- Semantic status indicators and multilingual navigation.

## Engineering hardening

HTTP response bodies are consumed in the affected gateway tests.
Repeated paranoid Netty leak detection runs reported no leaks.

Operational resource directories reload data on navigation.
Active dispatch reservations prevent conflicting manual operations
in the interface, while the backend remains authoritative.

The frontend validates reservation and analytics response contracts.
Unavailable or invalid reservation data does not produce fabricated
availability indicators.

## Automated verification

| Component | Passed test executions |
| --- | ---: |
| Identity Service | 959 |
| Operations Service | 315 |
| API Gateway | 302 |
| Frontend | 413 |
| Total | 1989 |

Backend skipped tests: 0.
Netty leak reports in the consolidation run: 0.

Backend command: mvnw.cmd clean verify.
Netty leak detection level: paranoid.

Frontend command: npm.cmd run check.
Includes type checking, linting, formatting, coverage and build.

The frontend verification includes the local working tree,
including existing unrelated demo and institutional modifications.

## Manual integration evidence

The local pilot was exercised using synthetic operational records.

DSP-001:
- Completed delivery.
- Delivered cargo weight: 1500 kg.
- Recorded simulated trip duration: 165.45 seconds.

DSP-002:
- Planned with a separate 2500 kg cargo order.
- Vehicle, driver and cargo displayed active reservations.
- Fleet allocation indicator increased from 0% to 100%.
- Cancellation released the operational resources.
- Cargo returned to the ready state.
- Previous delivery metrics remained unchanged.

Both dispatch outcomes were confirmed directly in PostgreSQL.

## Operational boundaries

The pilot currently supports TRUCK dispatches with CE drivers.
Driver license validity uses the Europe/Madrid business timezone.

Analytics delivery indicators cover the last 30 calendar days.
Dispatch history totals are all-time.
Fleet utilization represents current allocation, not driving time.

Resource directories use separate authenticated API reads.
They are not a single atomic cross-module snapshot.
Database constraints and transactional backend checks protect
against conflicting operations.

## Remaining production-readiness work

- Load and endurance testing.
- Production deployment and rollback validation.
- Backup restoration exercises.
- Broader browser and responsive-layout validation.
- Security and infrastructure review for the target deployment.
- Review of unrelated demo and institutional modifications.

Passing local tests does not establish production readiness.
No production deployment or remote publication is implied.

## Repository discipline

Engineering checkpoints use selective staging.
Unrelated working-tree changes are preserved.
No automatic push is performed.

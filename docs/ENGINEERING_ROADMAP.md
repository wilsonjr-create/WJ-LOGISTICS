# WJ Logistics — Engineering Roadmap

This roadmap differentiates **code already present** from **planned work**. A milestone is complete only when its acceptance criteria have been exercised, not merely documented.

## Baseline: present in the repository

- Java 21 / Spring Boot 4.2.0 multi-module Maven backend with API Gateway, Identity Service and Operations Service.
- Spring Security and JWT identity infrastructure with refresh-session mechanisms.
- PostgreSQL persistence, JPA adapters and Flyway migrations.
- Vehicle domain with validation, persistence and operational state transitions.
- React / TypeScript frontend with multilingual institutional pages and a login experience.
- Automated test source suites and Docker/Compose definitions.

**Not yet verified for this roadmap:** a clean end-to-end build on a new machine, a complete logistics use case, a hosted public demonstration, or all automated tests passing.

## Milestone 1 — Reproducible engineering baseline

**Goal:** make a clean checkout measurable and maintainable.

- [ ] Establish green CI on the current Java 21 baseline and supported frontend runtime.
- [ ] Verify Maven reactor builds, unit tests and integration tests.
- [ ] Verify frontend linting, formatting, type checks, unit tests and production build.
- [ ] Document safe local startup, configuration templates and database initialization.
- [ ] Verify authenticated browser-to-gateway connectivity over HTTPS in an isolated environment.

**Done when:** a fresh checkout passes documented checks and a reviewer can reproduce a basic login and vehicle API flow.

## Milestone 2 — Java 25 migration

**Goal:** make Java 25 the actual runtime/build target rather than just a portfolio keyword.

- [ ] Check supported Java 25 configuration across the Maven parent and all services.
- [ ] Update compiler/runtime, build container images and CI in one coordinated change.
- [ ] Re-run security, persistence, integration and API Gateway tests.
- [ ] Record any dependency and plugin compatibility changes.

**Done when:** Java 25 builds and executes the complete verified backend stack without regressions.

## Milestone 3 — Complete logistics business workflow

**Goal:** demonstrate a coherent logistics domain beyond vehicle registration.

- [ ] Implement drivers with eligibility and availability rules.
- [ ] Implement shipments/deliveries with customer, origin, destination and status history.
- [ ] Allocate vehicles and drivers with transactional checks against availability.
- [ ] Prevent invalid dispatch and transition sequences through explicit domain invariants.
- [ ] Add pagination, filtering and auditable operational events.
- [ ] Add API contract and integration tests for the full dispatch-to-delivery sequence.

**Done when:** an authenticated user can create a shipment, allocate available resources, dispatch it, update status and inspect its timeline.

## Milestone 4 — Full-stack operational experience

**Goal:** connect business APIs to a usable operational application.

- [ ] Create protected application routes and role-appropriate operational views.
- [ ] Implement fleet and delivery dashboards backed by real API responses.
- [ ] Add loading, empty, validation and error states.
- [ ] Verify accessibility and responsive behavior.
- [ ] Add Playwright tests for key authenticated workflows.

**Done when:** the business flow is usable through the browser, not just API clients.

## Milestone 5 — Interview-ready portfolio release

**Goal:** provide evidence that an international reviewer can verify.

- [ ] Publish an architecture decision record (ADRs) for key tradeoffs.
- [ ] Document API behavior with OpenAPI and tested example requests.
- [ ] Create safe synthetic demo data and isolated, non-privileged demo access.
- [ ] Add architecture diagrams, screenshots and a short walkthrough.
- [ ] Verify Docker/CI results and publish a transparent known-limitations list.
- [ ] Write an English case study of engineering challenges and outcomes.

**Done when:** another developer can understand, build, test and demonstrate the project without private credentials or exaggerated business claims.

## Engineering principles

Prioritize completed vertical slices, honest implementation status, security, readable code, automated tests and a clear separation of domain rules from infrastructure. Do not add distributed components solely for appearance; every architectural choice should be justified by a real engineering need.

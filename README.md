# WJ Logistics

**A non-commercial logistics software engineering portfolio project.**

WJ Logistics is a fictional transport-technology platform designed to demonstrate backend engineering, secure identity management, API design, automated testing, and eventually complete logistics workflows.

> **Status: in active development.** The organization and brand are fictional. The software is not marketed or operated as a real logistics company. No real customers, commercial fleet, live GPS tracking, service availability, or production deployment are claimed.

## Current architecture

```mermaid
flowchart LR
  WEB["React / TypeScript frontend"]
  GATE["Spring Cloud API Gateway"]
  ID["Identity Service"]
  OPS["Operations Service"]
  IDDB[("PostgreSQL — identity")]
  OPSDB[("PostgreSQL — operations")]
  WEB -->|"HTTPS API requests"| GATE
  GATE --> ID
  GATE --> OPS
  ID --> IDDB
  OPS --> OPSDB
```

| Component | Implemented scope |
| --- | --- |
| **API Gateway** | Routes for authentication and vehicles, request controls, fallbacks and circuit breakers |
| **Identity Service** | Login, JWT-based authentication, refresh-session management and security-oriented tests |
| **Operations Service** | Vehicle registration, lookup, filtering, mileage updates and lifecycle transitions |
| **Frontend** | React/TypeScript institutional website, English/Portuguese/Spanish content and a secure login interface |
| **Persistence** | PostgreSQL, JPA/Hibernate, Flyway database migrations and isolated identity/operations databases |
| **Developer environment** | Multi-module Maven build, Docker/Compose configurations, unit and integration test suites |

The implemented API routes currently cover authentication (`/api/v1/auth/**`) and fleet vehicles (`/api/v1/vehicles/**`). A complete delivery lifecycle, driver assignment, shipment tracking, operational dashboard and public demo are **planned**, not presented as complete.

## Technology

- **Backend:** Java **21 (current repository configuration)**, Spring Boot **4.2.0**, Spring Cloud Gateway, Spring Security, JPA/Hibernate, Maven.
- **Data:** PostgreSQL 17, Flyway.
- **Frontend:** React, TypeScript, Vite, Tailwind CSS.
- **Testing and tooling:** JUnit, Mockito, frontend component tests, Playwright, Docker Compose.

Java 25 is a **planned upgrade**, not a completed migration. The upgrade must be supported by successful compilation, tests and container verification.

## Getting started

### Backend

From the `backend` directory:

```bash
./mvnw verify
```

On Windows, use `mvnw.cmd verify`. Some integration tests require a working Docker environment and applicable test dependencies.

### Frontend

Use the Node.js and npm versions specified in `frontend/.nvmrc` and `frontend/package.json`.

```bash
cd frontend
npm ci
npm run dev
```

Frontend quality checks:

```bash
npm run check
```

The frontend's secure workspace uses an HTTPS API gateway endpoint. Local service startup requires appropriate environment configuration, database credentials, and JWT key material. Do not commit secrets or disable certificate verification.

### Containers

See `compose.microservices.yml` for the isolated services and databases. The Compose configuration expects environment variables and secrets to be supplied securely before starting the stack.

## Project documentation

- [Engineering roadmap](docs/ENGINEERING_ROADMAP.md)
- [Institutional site implementation](frontend/docs/institutional-website.md)
- [Authentication architecture](frontend/docs/authentication.md)
- [Secure workspace](frontend/docs/premium-login.md)

## Portfolio focus

This project is intended to demonstrate realistic software engineering decisions, not simulated business achievements. Upcoming milestones prioritize an observable end-to-end logistics workflow, maintainable architecture, test coverage, and a reproducible technical demonstration.

**Author:** [Wilson da Silva Wanderley Junior](https://github.com/wilsonjr-create)

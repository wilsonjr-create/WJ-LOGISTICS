# WJ Logistics

A logistics operations platform with a Java/Spring Boot microservice backend, a React/TypeScript dashboard and an isolated interactive demo based on the Spanish road network.

- Fleet and delivery tracking, driver and truck registries, cargo and delivery history.
- Operational analytics, reporting and multilingual responsive interfaces.
- API gateway, identity and operations services, PostgreSQL, Flyway, Docker Compose and Prometheus.
- Real road geometry with simulated vehicles; not live GPS telemetry.

## Verified release candidate (December 2026)

[Release notes, exact audited images and engineering evidence](docs/releases/2026-12-17.md) | [Runtime security baseline](docs/security/runtime-hardening-2026-12-17.md)

The release passed 2,119 automated tests, seven Critical/High runtime image scans, and isolated HTTPS, microservice, database and dashboard integration checks. Validated locally; not publicly deployed.

## Development

Use the repository's Maven wrapper in backend (mvnw.cmd -B -ntp clean verify on Windows) and npm ci, npm run lint, npm test, and npm run build in frontend. See the release notes for validated image references, operational constraints and the existing environment and secret contracts.

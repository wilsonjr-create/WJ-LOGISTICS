# WJ Logistics - CI and Release Engineering

## Status

Local release engineering checkpoint: 2026-12-16.

The workflow has been created and validated with Actionlint.
Remote GitHub Actions execution remains pending.

## Continuous integration

Workflow: .github/workflows/ci.yml.

Events:

- Push to main.
- Pull requests targeting main.
- Manual workflow dispatch.

Jobs run independently on Ubuntu 24.04 hosted runners.

## Backend quality gates

- Eclipse Temurin Java 25.
- Maven Wrapper.
- Full Maven clean verify.
- JaCoCo coverage requirements.
- Integration tests using disposable Testcontainers resources.
- Runtime Docker image builds for all three Java services.
- Non-root runtime user verification.
- Application JAR and health probe artifact verification.

Local commands:

    cd backend
    .\mvnw.cmd -B -ntp clean verify

The Linux workflow uses bash ./mvnw.

Coverage thresholds must not be reduced to bypass failed builds.

## Frontend quality gates

Node.js version is controlled by frontend/.nvmrc.

The workflow requires npm 11.20.0 and uses the committed lockfile.

Local commands:

    cd frontend
    npm ci --no-audit --no-fund
    npm run check

The check script includes TypeScript, ESLint, Prettier,
Vitest coverage and the production build.

Browser end-to-end tests are not yet included in this workflow.

## Observability quality gates

- GitHub Actions workflow validation with Actionlint.
- Prometheus configuration validation.
- Prometheus alert rule syntax validation.
- Synthetic alert rule tests.
- Grafana dashboard metadata validation.

The Actionlint and Prometheus images are pinned by digest.

The workflow does not require access to the live integration
environment or its administrator credentials.

## Security

GitHub Actions references are pinned to full commit SHAs.

The workflow requests read-only repository content permissions.

Checkout does not persist credentials.

Production secrets are not referenced.

The workflow does not publish images, deploy services,
modify production databases or create GitHub Releases.

Action revisions must be reviewed before updating their pins.

Pinned workflow dependencies do not eliminate all supply-chain
risks. Application dependency and base image reviews remain
separate engineering responsibilities.

## Build artifacts

Successful backend runs retain verified application JARs
and JaCoCo XML reports.

Successful frontend runs retain the generated dist directory.

Artifact retention: 14 days.

CI build artifacts are not production-approved releases.

Container images are built and verified but not pushed to a registry.

## Verified local baseline

The isolated release verification established:

- Identity Service: branch coverage of 87.19 percent.
- Operations Service: branch coverage of 81.905 percent.
- Monitoring security: 8 of 8 branches covered in each service.
- Full backend Maven verification: PASS.
- Frontend: 413 tests passed and all configured quality gates passed.
- Frontend production build: PASS.
- GitHub Actions workflow lint: PASS.

The integration commit preserved unrelated frontend working files.

## Remaining release engineering work

- First successful hosted GitHub Actions execution.
- Linux runner compatibility verification.
- Required status checks and branch protection.
- Browser end-to-end tests.
- Automated dependency and vulnerability management.
- Immutable release image publication.
- Deployment approval and rollback policies.
- Production release and incident management procedures.

This workflow implements continuous integration only.
Continuous delivery and production deployment remain separate
approval-controlled phases.

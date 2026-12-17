# WJ Logistics — Engineering validation and release status

**Evidence date:** 2026-12-17.
**Validated Git checkpoint:** `26642914af23f984ecdefa86c58c66c2d3917a89`.

## Current disposition

The release candidate passed the recorded local S13A build and vulnerability gate, S14 integration validation, and S15 metadata/checkpoint finalization. The source commit was pushed to `main` and its remote SHA matched. This does not mean public hosting, publication of container images or a fully green hosted workflow.

| Gate | Recorded result | Scope |
| --- | --- | --- |
| P01 / R01A / A01 / Q01 | Pass | Local performance, stylesheet refactor (8 sheets to 3), responsive audit and quality gates |
| S13A backend | 1,648 tests passed; coverage gates passed | Maven reactor, local |
| S13A frontend | 471 tests in 50 files passed; lint and production/demo builds passed | Vitest, React/TypeScript, local |
| S13A runtime image review | 7/7 passed | Docker Scout, Critical/High severity filter and exact image IDs |
| S14 artifact integrity | 23/23 demo and 17/17 production files matched | Release manifest |
| S14A | Pass | Isolated HTTPS and access-control boundary, 4/4 scrape targets, 4/4 alert rules |
| S14B | Pass | 2 Flyway migrations, restricted runtime role, session issuance/capacity/revocation, retention, 80 browser layouts and 5 interactions |
| S15 | Pass | 4 normalized Compose models compared; source material preserved; local commit and clean worktree |
| Git push | Pass | Local and remote main commit matched |

## Hosted continuous integration

[GitHub Actions run #1](https://github.com/wilsonjr-create/WJ-LOGISTICS/actions/runs/50154086290) was inspected against the release commit. It completed with an overall **failure**.

| Hosted job | Outcome | Evidence |
| --- | --- | --- |
| Backend Quality Gates | Pass | Java 25 setup, Maven verify and coverage, container build/runtime checks, artifacts |
| Observability Quality Gates | Pass | Actionlint, Prometheus configuration/rules/tests, Grafana metadata |
| Frontend Quality Gates | Blocked | Dependency install, TypeScript and ESLint passed; Prettier rejected `src/features/demo/madridRoadRoutes.json` |

The coverage and build stages after the formatting gate were not reached in that hosted frontend job. This is separate from the successful local S13A frontend evidence. No code, formatting or CI setting is modified by this documentation.

Suggested next maintenance task: format only the affected route JSON using the repository's locked Prettier, verify semantic equality of the JSON before/after, run `npm run check` and the demo build, then verify the hosted workflow. Do not remove the formatting gate, reduce coverage thresholds or reuse the previously audited source fingerprint for a changed source artifact.

## Security evidence

The seven approved **local candidate artifacts** cover API gateway, identity, operations, demo server, demo edge, PostgreSQL and Prometheus. Their exact image IDs, local tags and artifact hashes are preserved in the [release record](../releases/2026-12-17.md) and [machine-readable manifest](../releases/2026-12-17-validation.json).

- The pass is specific to the configured scan filter and database snapshot; it is not a guarantee of zero vulnerabilities.
- Grafana is outside the default approved release because residual High findings remain; its optional profile is trusted-local only.
- The S14B laboratory validated two Flyway migrations and explicit denials for runtime table creation, deletion/truncation of sessions, credential digest modification and reading Flyway history.
- The final HTTPS gateway rejected anonymous vehicle access and did not expose external actuator metrics routes.
- The laboratory did not replace persistent operational databases or publish containers.

## Earlier recovery and observability checkpoints

The December 15 [disaster-recovery runbook](disaster-recovery-runbook.md) records 10 tables and 40 laboratory records restored with matching data fingerprints, 77 semantic SQL regression checks and six additional successful isolated restore exercises. It tested only the Identity and Operations databases; do not treat it as a complete disaster-recovery drill or production RTO/RPO.

The [observability runbook](observability-runbook.md), [performance baseline](operations-performance-baseline.md), [CI runbook](ci-release-runbook.md) and [supply-chain review](supply-chain-security-runbook.md) preserve earlier results. Superseded image references and earlier test counts describe their own checkpoints, not the S15 release.

## Public rollout acceptance checklist

Before representing WJ Logistics as publicly usable:

1. Triage the hosted CI failure and obtain a complete successful hosted run.
2. Build or distribute immutable approved artifacts and record digests; scan actual deployed artifacts again.
3. Provision an isolated environment, credentials, TLS and network restrictions; test browser origin/session and rate limiting behind the real ingress.
4. Verify availability and external dependency terms, logging, resource budget, data retention, backup and rollback.
5. Run the functional and responsive browser checks against the public origin and verify access without a development machine.
6. Keep all management and private application endpoints inaccessible to anonymous demo visitors.

**Public deployment: not performed.** The repository is private at the date of inspection. The portfolio can be shared as a credential-free case study; source access and public visibility are separately controlled.

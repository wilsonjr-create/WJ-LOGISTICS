# WJ LOGISTICS - Supply Chain Security Runbook

## 1. Scope

This document records release engineering security validation
performed against commit e23cb2d on December 16, 2026.

Scope:

- API Gateway
- Identity Service
- Operations Service
- PostgreSQL 17
- Prometheus
- Grafana
- Frontend dependency inventory
- CI image verification

The original operational environment was not redeployed.

## 2. Initial security inventory

The initial audit reported:

- Six unique runtime images.
- Two frontend dependency scan profiles.
- One CRITICAL vulnerability occurrence.
- Sixty-two HIGH vulnerability occurrences.

Raw scanner findings are retained without suppression.

The audit does not establish the absence of all vulnerabilities.

## 3. Java runtime remediation

The integration service Dockerfiles use a digest-pinned
Eclipse Temurin Java 25 runtime.

The following Ubuntu packages were updated:

| Package | Audited version |
| --- | --- |
| libc6 | 2.43-2ubuntu2.8 |
| libc-bin | 2.43-2ubuntu2.8 |
| libc-gconv-modules-extra | 2.43-2ubuntu2.8 |
| locales | 2.43-2ubuntu2.8 |

The targeted remediation addressed CVE-2026-136270.

The final source-built application images reported zero
CRITICAL and zero HIGH findings in the recorded scan.

Application execution remains non-root, UID/GID 10001.

JAR and container health probe integrity were verified.

## 4. PostgreSQL candidate

PostgreSQL 17.12 was validated using the digest-pinned candidate:

    postgres@sha256:f2febad71654f3a3a0585a140ec675e31956eb6503418d72f81e5b9a59350ef8

Both reference and candidate reported server version 170012.

Recovery validation:

- Four transactional restores succeeded.
- Identity database: four tables fingerprinted.
- Operations database: six tables fingerprinted.
- Both reference/candidate fingerprint comparisons matched.
- Original backup checksums remained unchanged.

The candidate retains one CRITICAL and twenty-five HIGH
raw findings associated with the embedded gosu Go binary.

Binary analysis with govulncheck found no vulnerabilities
affecting detected code paths in the analyzed binary.

This is limited applicability evidence, not proof of
absence of vulnerable or reachable code.

The scanner also reported an Alpine EOL detection warning.

The raw findings remain open for review and upstream maintenance.

## 5. Prometheus

The audited candidate is Prometheus v3.17.0:

    prom/prometheus@sha256:a6f2ddb4d32d78318cb4b13444db5bc15121785be19b74599ae1067a9a20761c

The recorded candidate scan reported zero CRITICAL
and zero HIGH findings.

Configuration, alert rules and synthetic rule tests passed.

## 6. Grafana

The Grafana 13.4.0 image is derived from a digest-pinned
upstream image using a versioned security Dockerfile.

Audited Alpine package versions:

| Package | Version |
| --- | --- |
| busybox | 1.37.0-r32 |
| busybox-binsh | 1.37.0-r32 |
| ssl_client | 1.37.0-r32 |
| libcrypto3 | 3.5.10-r0 |
| libssl3 | 3.5.10-r0 |

Grafana retains non-root runtime user 472.

The final image scan reported zero OS-level CRITICAL/HIGH
findings and two residual HIGH dependency findings:

- CVE-2026-21728
- CVE-2026-28377

Both findings reference the bundled Tempo datasource binary.

Recorded verification includes:

- Official fixed-version advisory evidence.
- Upstream fix commit ancestry.
- Binary-level govulncheck analysis.
- SHA256 integrity of the affected plugin binary.

The verified ancestry supports the presence of fixes
despite the scanner's reported pseudo-version.

No vulnerability suppression was applied.

Revalidate this evidence when the binary or advisory changes.

## 7. Final candidate findings

| Component | CRITICAL | HIGH |
| --- | ---: | ---: |
| API Gateway | 0 | 0 |
| Identity Service | 0 | 0 |
| Operations Service | 0 | 0 |
| PostgreSQL | 1 | 25 |
| Prometheus | 0 | 0 |
| Grafana | 0 | 2 |
| Total | 1 | 27 |

HIGH occurrences decreased from 62 to 27.

This represents a reduction of approximately 56.45 percent.

The unresolved CRITICAL finding remains visible.

These results refer to the recorded scanner database
snapshot, not a guarantee of current security status.

## 8. Integrated laboratory validation

An independently isolated seven-service environment
validated the preceding audited candidate images.

Results:

- Seven isolated runtime containers.
- Verified HTTPS certificate.
- Three real synthetic account logins.
- Twenty-six HTTP authentication and authorization assertions.
- JWT tampering rejection.
- CSRF protection.
- Role-based authorization.
- Refresh token rotation and revocation.
- PostgreSQL persistence.
- Four healthy Prometheus targets.
- Four healthy live alert rules.
- Twelve Grafana dashboard panels.

The disposable laboratory was subsequently removed.

Original operational containers and volumes were preserved.

The final versioned Dockerfile builds were independently
rescanned and their application artifacts verified.

The earlier integrated laboratory did not use those exact
final source-built image IDs.

Repeat integrated validation before operational activation.

## 9. Reproduction and maintenance

From a clean source checkout:

1. Run the full Maven verification lifecycle under Java 25.
2. Build each service using its repository Dockerfile.
3. Explicitly build the Grafana security image.
4. Validate merged Compose configuration and image references.
5. Verify non-root execution and application artifact integrity.
6. Scan every final image with an updated vulnerability database.
7. Review all residual findings and upstream advisories.
8. Repeat the isolated integration and authentication tests.

Digest pins and exact package versions make dependencies
explicit. They do not guarantee bit-for-bit reproducibility.

Distribution package availability must be monitored.

Do not silently remove version pins when builds fail.

## 10. Deployment and rollback

Before deployment:

- Verify the actual integration Compose overlay.
- Confirm that the audited image references have not been overridden.
- Generate fresh database backups and verify checksums.
- Preserve previous runtime images and configuration.
- Test monitoring storage compatibility.
- Obtain explicit deployment authorization.

No operational deployment was performed during this audit.

Database and monitoring storage upgrade compatibility
against the original live volumes remains unverified.

Alert notification delivery remains outside verified scope.

Remote GitHub Actions execution remains pending.

The standalone and isolated demo Compose environments
are outside this integration image remediation scope.

## 11. Evidence inventory

Original evidence is retained outside the Git repository:

    %LOCALAPPDATA%\WJ-LOGISTICS\supply-chain

Primary validation reports:

| Checkpoint | Report identifier |
| --- | --- |
| Initial inventory | 09E3A-20261216-012938 |
| PostgreSQL applicability | 09E3C1-20261216-014135 |
| Image candidates | 09E3D-20261216-014415 |
| OS remediation | 09E3E1-20261216-015143 |
| Residual dependency analysis | 09E3F-20261216-015650 |
| Application image validation | 09E3G-20261216-015846 |
| Database recovery | 09E3H1-20261216-020904 |
| Integrated laboratory | 09E3H2B-20261216-021419 |
| Authentication validation | 09E3H2C-20261216-021856 |
| Laboratory closure | 09E3H3-20261216-022007 |
| Versioned configuration | 09E3I1-20261216-022208 |
| Source security rebuild | 09E3I2-20261216-022342 |

Raw security reports, credentials and operational
database backups must not be committed to Git.

## 12. Audited source checksums

SHA256 checksums recorded before Git line-ending normalization.

| File | SHA256 |
| --- | --- |
| backend/api-gateway/Dockerfile | 4B8396A9A361CAE33C27D674CEE917118AC1386DA64564B14DC67040867D9BCB |
| backend/identity-service/Dockerfile | D451255972CC268E116F08910E1926735BB2491E2BAFE4EE7C5B9A8744C9911B |
| backend/operations-service/Dockerfile | 3B9F6BD010518180EA1438EB4EA2297024E6CD93DF3AD7896B0542618A462189 |
| compose.microservices.yml | D60E45564CE23847FA252AA5717511BD8983A3C900F8F56A01AFEF157285627B |
| compose.monitoring.yml | F0211874EB19727B7A81A8F9DDBF609E7CC637246F9726FFB7A2F2204E869393 |
| infra/monitoring/Dockerfile.grafana | 4D58895A05DC82F7D969114166FC9850080F3761AFB94AF70B7738A568761494 |
| .github/workflows/ci.yml | A9EBF582967246C7A2FA008781208064DD62D4ACE6E830567AFAD353DD6ED808 |

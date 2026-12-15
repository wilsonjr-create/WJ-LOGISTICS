# WJ Logistics - Disaster Recovery Runbook

| Document control | Value |
| --- | --- |
| System | WJ Logistics |
| Classification | Engineering / Operational Readiness |
| Version | 1.0 |
| Validation date | 2026-12-15 |
| Database platform | PostgreSQL 17 |
| Environment | Local isolated Docker laboratory |
| Engineering checkpoint | 09C.5 |
| Validation status | Database recovery verified within tested scope |

## 1. Executive Summary

WJ Logistics uses separate PostgreSQL databases for its Identity
and Operations services.

A controlled disaster recovery exercise was conducted to verify
logical backup integrity, isolated restoration, data consistency,
database structure, semantic equivalence and recovery duration.

Both database archives were successfully restored.

All ten application and migration-history tables were recovered,
and the fingerprints of all 40 records matched their respective
source tables at the time of the integrity comparison.

Six additional independent restoration exercises completed
successfully with zero observed restoration failures.

This evidence establishes a local database recovery baseline.
It does not establish a production availability guarantee or
complete application disaster recovery capability.

## 2. Architecture and Recovery Scope

The tested architecture consists of:

- API Gateway
- Identity Service
- Identity PostgreSQL database
- Operations Service
- Operations PostgreSQL database
- Docker-based service orchestration
- Flyway database migrations

The isolated demo environment was excluded from this exercise.

### 2.1 Recovery topology

```mermaid
flowchart LR
    I[Identity Database] --> IB[Identity Backup]
    O[Operations Database] --> OB[Operations Backup]

    IB --> V[SHA-256 Verification]
    OB --> V

    V --> IR[Isolated Identity Restore]
    V --> OR[Isolated Operations Restore]

    IR --> D[Data Integrity Verification]
    OR --> D

    D --> S[Semantic Schema Validation]
    S --> B[Recovery Benchmark]
    B --> E[Engineering Evidence]
```

Recovery containers were created without published ports,
without application network access and without reusing
the original database volumes.

## 3. Recovery Inventory

### Identity Database

| Table | Records validated |
| --- | ---: |
| flyway_schema_history | 3 |
| refresh_token_families | 12 |
| refresh_tokens | 13 |
| users | 1 |
| Total | 29 |

### Operations Database

| Table | Records validated |
| --- | ---: |
| cargo_orders | 2 |
| customers | 1 |
| dispatches | 2 |
| drivers | 1 |
| flyway_schema_history | 4 |
| vehicles | 1 |
| Total | 11 |

Total validated tables: 10.

Total validated records: 40.

The record counts describe the laboratory dataset only.

## 4. Backup Strategy

### 4.1 Backup format

The tested backup procedure uses PostgreSQL logical backups
in custom archive format.

Each archive is independently generated for its database.

The backup procedure includes:

1. Database readiness verification.
2. Database and username discovery.
3. Logical backup generation using pg_dump.
4. Archive catalog inspection using pg_restore.
5. Binary-safe transfer to protected host storage.
6. Source and destination SHA-256 comparison.
7. Backup manifest generation.
8. Temporary archive cleanup.
9. Source database readiness verification.

### 4.2 Backup results

| Database | Archive bytes | Duration | SHA-256 |
| --- | ---: | ---: | --- |
| Identity | 17082 | 0.807 s | Verified |
| Operations | 21634 | 0.713 s | Verified |

Combined archive size: 38716 bytes.

Sum of measured backup durations: 1.520 seconds.

The combined duration excludes orchestration overhead
outside the individual backup measurements.

### 4.3 Backup manifest

Each backup manifest records:

- Database component and source container.
- Database name and PostgreSQL major version.
- Archive filename and size.
- SHA-256 checksum.
- Archive catalog validation status.
- Backup duration and UTC creation timestamp.

The backup manifest must be stored together with the archives.

A checksum detects unexpected archive changes.
It does not independently establish archive authenticity
if the manifest can also be modified.

## 5. Recovery Preconditions

Before starting a recovery:

1. Identify the incident and affected components.
2. Obtain authorization from the recovery owner.
3. Preserve relevant logs and incident evidence.
4. Determine the last known-good backup.
5. Validate archive size and SHA-256 checksums.
6. Confirm PostgreSQL version compatibility.
7. Confirm sufficient storage and compute resources.
8. Establish an isolated recovery environment.
9. Prevent unintended application traffic.
10. Record the recovery start time.

Never overwrite the existing database volumes during
an initial recovery investigation.

## 6. Backup and Restore Command Reference

The following examples illustrate the tested procedure
for a single database. Repeat separately for Identity
and Operations.

Replace variables with verified environment-specific values.

Execute commands individually and stop immediately if
a native command returns a nonzero exit code.

### 6.1 Generate and validate a logical backup

```powershell
docker exec $source pg_dump `
    --username=$db `
    --dbname=$db `
    --format=custom `
    --compress=6 `
    --no-owner `
    --no-privileges `
    --file=$remoteFile

docker exec $source pg_restore --list $remoteFile

docker exec $source sha256sum $remoteFile

docker cp "${source}:$remoteFile" $localFile

Get-FileHash -LiteralPath $localFile -Algorithm SHA256
```

Use unique archive filenames and a protected local directory.

Compare both checksums before accepting the archive.

Do not use text-mode PowerShell redirection for binary
PostgreSQL archives.

Remove only the temporary archive created by the current
backup operation after verifying the local copy.

### 6.2 Provision an isolated recovery database

The recovery container must use:

- A unique, verified container name.
- The validated PostgreSQL image.
- A fresh database volume.
- Network mode none.
- No published ports.
- A newly generated temporary credential.
- Explicit recovery-run labels.

Inject the temporary credential through an approved secret
handling mechanism. Never place actual passwords in source
control or diagnostic transcripts.

Wait for the recovery database to accept connections.

### 6.3 Restore the verified archive

```powershell
docker cp $localFile "${recovery}:/tmp/recovery.dump"

docker exec $recovery sha256sum /tmp/recovery.dump

docker exec $recovery pg_restore `
    --username=$db `
    --dbname=$db `
    --no-owner `
    --no-privileges `
    --exit-on-error `
    --single-transaction `
    /tmp/recovery.dump

docker exec $recovery pg_isready
```

Compare the transferred archive checksum before restoration.

Never execute the restoration command against an unverified
container name or a live source database.

### 6.4 Restore acceptance criteria

- Archive checksum matches the backup manifest.
- PostgreSQL restoration exits successfully.
- Database connection succeeds.
- Expected tables are present.
- Row counts match the validated recovery reference.
- Data fingerprints match.
- Database constraints and indexes pass validation.
- Flyway migration history is healthy.
- Recovery network isolation remains enforced.

Do not authorize application cutover based solely on
a successful pg_restore exit code.

## 7. Initial Restoration Results

| Measurement | Identity | Operations |
| --- | ---: | ---: |
| Restored tables | 4 | 6 |
| SQL restore duration | 0.268 s | 0.245 s |
| Initial laboratory recovery | 8.409 s | 3.686 s |
| Network isolation | PASS | PASS |
| Database connectivity | PASS | PASS |

Initial laboratory recovery timings include container
provisioning, startup, archive handling, restoration and
the initial database inspection.

The later benchmark used a more explicit data fingerprint
validation step and should be treated as a separate baseline.

## 8. Data Integrity Validation

Data integrity was evaluated using read-only transactions
and deterministic SHA-256 table fingerprints.

The verification procedure included:

- Row counts.
- Canonical JSON representation of table records.
- Deterministic ordering of individual record hashes.
- Table-level SHA-256 fingerprint generation.
- Column definitions.
- Constraint definitions.
- Index definitions.
- Sequence inspection where applicable.
- Row-level security configuration flags.
- Flyway migration status.

The initial comparison produced 22 checks:

- 15 exact matches.
- 7 structural fingerprint mismatches.
- Zero data fingerprint mismatches.

The structural mismatches were investigated rather than
discarded or automatically accepted.

## 9. Structural and Semantic Equivalence

A property-level structural comparison evaluated
887 database metadata properties.

| Result | Count |
| --- | ---: |
| Exact property matches | 876 |
| SQL definition differences | 11 |
| Total properties compared | 887 |

All remaining differences were restricted to nine CHECK
constraint definitions and two partial unique index definitions.

### 9.1 Root cause

The original catalog represented certain VARCHAR arrays
using an array-level cast to TEXT[].

The restored catalog represented the same expressions
using individual element casts to TEXT.

Example original expression:

```sql
(ARRAY[
    'ACTIVE'::character varying,
    'INACTIVE'::character varying
])::text[]
```

Example restored expression:

```sql
ARRAY[
    ('ACTIVE'::character varying)::text,
    ('INACTIVE'::character varying)::text
]
```

### 9.2 Validation approach

The validation process:

1. Retrieved the live catalog definitions.
2. Confirmed the definitions matched the diagnostic evidence.
3. Applied a strictly limited transformation to the known
   VARCHAR-array-to-TEXT-element cast pattern.
4. Required exact equality after that transformation.
5. Evaluated both array expressions using PostgreSQL.
6. Tested permitted values, invalid values and NULL.

### 9.3 Semantic verification results

| Verification | Result |
| --- | --- |
| Definitions verified | 11/11 |
| Structural table mismatches resolved | 7/7 |
| SQL regression cases | 77/77 |
| Failed regression cases | 0 |
| Database modifications | None |

No application constraints, indexes or migrations
were modified to obtain these results.

The original mismatch evidence was preserved.

This validation is specific to the observed expressions.
It is not a general-purpose SQL equivalence engine.

## 10. Recovery Time Benchmark

Three additional independent restoration exercises
were conducted for each database.

Each iteration created a fresh isolated PostgreSQL
container using the validated image.

Recovery timing included:

- Container provisioning.
- PostgreSQL startup.
- Archive transfer.
- Archive checksum verification.
- Logical restoration.
- Data fingerprint verification.

Cleanup was performed after the timed interval.

### 10.1 Individual results

| Database | Run | Startup | SQL restore | Validated recovery |
| --- | ---: | ---: | ---: | ---: |
| Identity | 1 | 2.877 s | 0.233 s | 3.431 s |
| Identity | 2 | 2.826 s | 0.239 s | 3.395 s |
| Identity | 3 | 2.762 s | 0.280 s | 3.353 s |
| Operations | 1 | 2.734 s | 0.244 s | 3.297 s |
| Operations | 2 | 2.768 s | 0.240 s | 3.311 s |
| Operations | 3 | 2.739 s | 0.246 s | 3.298 s |

### 10.2 Recovery statistics

| Metric | Identity | Operations |
| --- | ---: | ---: |
| Minimum | 3.353 s | 3.297 s |
| Median | 3.395 s | 3.298 s |
| Maximum | 3.431 s | 3.311 s |
| Average | 3.393 s | 3.302 s |
| Median SQL restore | 0.239 s | 0.244 s |
| Successful restorations | 3/3 | 3/3 |

Overall benchmark results:

- Successful restorations: 6/6.
- Observed restoration failures: 0.
- Data fingerprint mismatches: 0.
- Remaining benchmark containers: 0.

The two original recovery-reference containers were retained
for investigation and follow-up verification.

### 10.3 Benchmark limitations

The benchmark used a small dataset, locally available
container images and existing Docker infrastructure.

It does not represent recovery from host destruction,
large-scale database corruption or regional infrastructure
failure.

Three repetitions per database are sufficient for an
initial laboratory baseline, not a production percentile
or availability guarantee.

## 11. Recovery Objectives

Recovery Time Objective (RTO) describes the maximum
acceptable service recovery duration.

Recovery Point Objective (RPO) describes the maximum
acceptable data-loss interval.

The following are proposed pilot targets requiring
stakeholder approval.

| Objective | Proposed target | Status |
| --- | --- | --- |
| Application RTO | 15 minutes | Not validated |
| Application RPO | 24 hours | Not validated |

The database restoration benchmark is not the
application RTO.

The application RTO must include incident detection,
decision-making, backup retrieval, infrastructure
provisioning, database restoration, application startup,
security checks and functional acceptance.

RPO cannot be guaranteed without an implemented backup
schedule, successful backup monitoring and a verified
retention strategy.

Independent logical backups do not provide an atomic
cross-database recovery point.

## 12. Incident Response and Recovery Sequence

```mermaid
flowchart TD
    A[Incident detected] --> B[Assess impact and preserve evidence]
    B --> C[Select trusted backup]
    C --> D[Verify backup integrity]
    D --> E[Provision isolated environment]
    E --> F[Restore databases]
    F --> G[Validate data and schema]
    G --> H{Validation successful?}
    H -->|No| I[Block cutover and investigate]
    I --> C
    H -->|Yes| J[Restore application dependencies]
    J --> K[Run functional and security checks]
    K --> L{Approved for cutover?}
    L -->|No| I
    L -->|Yes| M[Controlled service restoration]
    M --> N[Monitor and document incident]
```

No production cutover was performed in this laboratory
exercise.

The application recovery and cutover stages remain
to be validated independently.

## 13. Application Recovery Checklist

Before any future production cutover:

- Verify Identity and Operations database connectivity.
- Restore required roles and database privileges.
- Verify Flyway migration compatibility.
- Restore service configuration and approved secrets.
- Validate JWT signing and verification infrastructure.
- Evaluate session invalidation and credential rotation.
- Validate user authentication and authorization.
- Validate customer and cargo-order workflows.
- Validate driver and vehicle availability.
- Validate dispatch business constraints.
- Validate API Gateway routing and TLS configuration.
- Confirm cross-service data consistency.
- Review logs and health indicators.
- Obtain explicit cutover authorization.
- Maintain a verified rollback path.

Restored authentication data requires special attention
because sessions or tokens may have been revoked after
the selected backup was created.

## 14. Security and Backup Governance

Database backups may contain personal information,
credential-derived data and authentication artifacts.

Required production controls include:

- Encryption at rest and in transit.
- Restricted backup access.
- Separate backup storage credentials.
- Off-host backup replication.
- Immutable or otherwise protected backup copies.
- Backup retention and deletion policy.
- Periodic restoration exercises.
- Backup integrity monitoring.
- Alerting on backup or restore failures.
- Secure handling of manifests and diagnostic evidence.

The local laboratory archives do not establish these
production security controls.

Never commit database archives, credentials, tokens,
private keys or raw database contents to Git.

Database owner and privilege restoration was excluded
from the tested logical recovery procedure.

## 15. Evidence Register

| Checkpoint | Evidence |
| --- | --- |
| 09C.0 | Environment preflight report |
| 09C.1 | Backup manifest and SHA-256 verification |
| 09C.2 | Isolated restore manifest |
| 09C.3 | Initial integrity comparison |
| 09C.3A | Structural difference analysis |
| 09C.3B.1 | SQL definition collection |
| 09C.3C | Semantic integrity report |
| 09C.4 | Recovery benchmark manifest |

Detailed operational evidence is retained separately
from the public engineering documentation.

Archive contents, machine-specific paths, credentials
and raw database records must not be published.

## 16. Remaining Production Readiness Work

The following capabilities remain unverified or
unimplemented within the scope of this exercise:

- Automated backup scheduling and retention.
- Encrypted and independently protected off-host backups.
- Point-in-time recovery using PostgreSQL WAL archives.
- Full restoration of roles and permissions.
- Coordinated cross-database recovery consistency.
- Recovery of service configuration and secrets.
- Full application disaster recovery exercise.
- Production-scale recovery benchmarking.
- Approved RTO and RPO objectives.
- Recovery alerting and incident ownership.
- Secure disposal of temporary recovery environments.

These limitations must remain visible in engineering
and production readiness assessments.

## 17. Engineering Conclusion

The WJ Logistics database disaster recovery laboratory
successfully demonstrated logical backup generation,
archive integrity verification, isolated restoration,
data fingerprint equivalence, targeted semantic schema
validation and repeatable recovery performance.

All six benchmark restoration attempts succeeded.

The results establish a documented and reproducible
database recovery baseline for the tested environment.

Production disaster recovery readiness requires
additional infrastructure, security, operational
and application-level validation.

---

Document: Disaster Recovery Runbook

System: WJ Logistics

Engineering checkpoint: 09C.5

Validation date: 2026-12-15

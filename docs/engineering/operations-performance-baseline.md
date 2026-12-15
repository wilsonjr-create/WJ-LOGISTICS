# Operations Performance Baseline

## Scope

Authenticated operational analytics over real HTTP,
using a disposable PostgreSQL Testcontainers database.

- Java 25 and Spring Boot.
- PostgreSQL 17.
- 1,000 vehicles.
- 1,000 drivers.
- 10,100 cargo orders.
- 10,000 completed dispatches.
- 100 planned dispatches.
- Real JWT validation using ephemeral test keys.
- Ten warmup requests excluded from measurements.
- Local Windows development environment.

## Initial benchmark

| Concurrency | Requests | p50 ms | p95 ms | p99 ms | Requests/s |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 64 | 25.19 | 28.96 | 29.57 | 38.50 |
| 4 | 64 | 34.99 | 48.75 | 69.48 | 106.14 |
| 8 | 64 | 45.53 | 65.49 | 82.55 | 161.14 |
| 16 | 64 | 95.42 | 131.81 | 167.28 | 151.25 |

## Extended benchmark

| Concurrency | Requests | p50 ms | p95 ms | p99 ms | Max ms | Requests/s |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 512 | 23.53 | 30.13 | 36.96 | 59.28 | 40.70 |
| 4 | 512 | 28.60 | 42.54 | 63.48 | 80.87 | 131.16 |
| 8 | 512 | 38.69 | 45.22 | 55.89 | 72.00 | 202.26 |
| 16 | 512 | 72.98 | 102.35 | 132.49 | 158.84 | 208.62 |
| 8 | 8192 | 36.32 | 45.15 | 61.74 | 107.42 | 214.37 |

All 10,240 measured responses passed status, cache-control
and operational indicator assertions.

Operations regression: 315 passed, zero failures,
zero errors and zero skipped tests.

## Reproduction

From the backend directory:

    mvnw.cmd -pl operations-service -am -Dtest=OperationsAnalyticsBenchmark test

The benchmark is opt-in and excluded from the regular test suite.

## Interpretation and limitations

Latency includes local HTTP round trips and response consumption.
Throughput includes client-side validation and scheduling overhead.

This is a closed-loop local workload, not a production capacity
guarantee. The final stage repeats concurrency eight with a
substantially larger request count.

No production latency SLA is established by these measurements.

The benchmark does not include gateway TLS overhead, login
throughput, concurrent dispatch writes, large directory responses,
or long-duration memory profiling.

The operational database and live containers are not modified.

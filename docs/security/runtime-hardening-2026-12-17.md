# Runtime security baseline (2026-12-17)

## Evidence and scope

The local S06/S07A1/S08 Docker Scout audits reported zero Critical and High findings for seven candidate image artifacts: API gateway, identity, operations, demo server, demo edge, PostgreSQL and Prometheus. Grafana is the eighth artifact and is NOT approved for public production deployment.

S09 removed the critical finding in the official Grafana-derived image but retained nine distinct High CVEs (17 package occurrences): CVE-2026-97050, CVE-2026-97048, CVE-2026-97047, CVE-2026-97044, CVE-2026-140044, CVE-2026-124747, CVE-2026-28377, CVE-2026-21728 and CVE-2026-107891. These findings must remain visible. Restrict the Grafana service to trusted local development with authentication and loopback-only publication. Keep the default release profile free of Grafana until a corrected image has been rebuilt, scanned and validated.

The S10A isolated Compose laboratory verified 4/4 Prometheus scrape targets, 4/4 alert rules, the exclusion of Grafana from the default profile, and 12/12 Grafana dashboard panels plus 4/4 datasource results. This is local evidence, not a production deployment or comprehensive assurance.

## Build and runtime contract

The audited local image tags are used explicitly in Compose. Application builds retain their existing application inputs and use the updated Java 25 runtime recipe. The demo server can be selected via WJ_DEMO_SERVER_IMAGE, and the existing WJ_DEMO_EDGE_IMAGE variable must point to the newly built and audited demo edge image. The PostgreSQL build recipe is infra/database/Dockerfile.postgres. Docker Compose build or the corresponding existing build pipeline can produce the local tags. Do not publish unverified rebuilds: scan the final image ID and run the integration gates again. Package repositories can change even when a base image is pinned. In particular, the Grafana APK upgrade is not a fully immutable build. Do not treat tag names alone as audit evidence.

Use the existing microservices, HTTPS, and monitoring Compose file set and its documented secret inputs. Grafana is omitted by default; use --profile local-observability only on a trusted local machine. The existing Grafana port remains 127.0.0.1:3001. Prometheus has no published port. Keep anonymous Grafana access and public alpha/release deployment disabled.

Prometheus DHI runs as UID/GID 65532 with TSDB path /var/prometheus. The new Compose volume wj_prometheus_dhi_data intentionally starts a fresh time series store. Existing wj_prometheus_data is preserved, not migrated or deleted by this source change. Schedule an independent backed-up ownership-compatible migration if old telemetry must be imported. Do not run docker compose down --volumes against existing operational projects.

Existing containers are not replaced by this source change; the old images and volumes remain intact until a separately approved rollout. A Grafana container already running must be stopped or recreated explicitly before a production rollout; a profile change alone does not stop it.

## Final local release validation

The remaining build, scan and integration gates listed at S11 were completed at S13/S13A and S14 on 17 December 2026. The five Java images and PostgreSQL were rebuilt from the verified source inputs; the pinned Prometheus artifact was retained. S14 verified the exact seven image IDs and the built frontend bytes. The validated Compose release mapping is recorded in [the release notes](../releases/2026-12-17.md).

This closes the recorded local release gate, not production deployment. Grafana remains excluded by default under the existing local-only security exception. Reassess that exception when corrected upstream images become available. Rebuilds and deployments require fresh artifact-level verification. Existing operational resources were not replaced by the S14 validation or the S15 metadata commit.

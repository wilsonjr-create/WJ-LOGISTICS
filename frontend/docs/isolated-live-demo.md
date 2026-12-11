# Isolated Live Demo

## Purpose

The demonstration is designed for recruiters and technical reviewers.
It presents the fictional WJ Logistics company without requiring
company registration or sharing private operator credentials.

## Isolation decisions

The private application and public demonstration must use separate
deployment configurations, database resources and authentication
boundaries.

Each demonstration visitor receives an independent synthetic workspace
identifier. All future demo operations, vehicle records, dispatch
commands and tracking events must be scoped to that workspace by
server-side authorization.

A workspace identifier supplied by a browser must never be accepted
as proof of workspace ownership.

Demo credentials must not grant access to private authentication or
private operations endpoints.

## Session foundation

The Identity Service contains an isolated demo session domain,
application service and PostgreSQL persistence adapter.

- Temporary workspace lease: 30 minutes.
- Provisional maximum active session count: 20.
- Random credential: 256 bits of entropy.
- Credential format: opaque and distinct from private JWTs.
- Credential persistence: SHA-256 digest only.
- Workspace identifier: server-generated UUID.
- Explicit revocation and expiration checks.
- Transactional admission capacity enforcement across instances.

The demo migration is located in `db/demo-migration`, outside the
private Identity Service migration location.

The demo adapter is not registered as an application component.
It must be explicitly wired to a dedicated demo data source before
public admission is enabled.

All service instances sharing a demo database must use the same
capacity configuration and synchronized clocks.

## Validation

PostgreSQL Testcontainers exercise credential issuance, digest
persistence, visitor identity isolation, expiration, revocation,
database constraints and concurrent admission.

No private identity database is used by these tests.

## Local HTTPS Edge in Docker Compose

Apply `compose.demo.edge.yml` after `compose.demo.yml`,
`compose.demo.runtime.yml` and `compose.demo.transit.yml` in the isolated
demo project. The `demo-edge` service joins only the internal transit network
and starts after the demo server passes its health check. Its HTTPS listener
binds to `127.0.0.1:8443` inside the container with no published port.

Set `WJ_DEMO_EDGE_IMAGE` to a local image built with
`infra/demo/Dockerfile.edge`. The build context contains the Dockerfile,
`DemoEdgeMain.java` and the packaged gateway JAR named `api-gateway.jar`.
Set `WJ_DEMO_EDGE_ORIGIN` to the canonical HTTPS origin accepted by the demo
browser routes.

Keep the TLS files outside the repository, readable by the container user
(`10001:10001`), and provide their paths through the following variables.

| Variable | File |
| --- | --- |
| `WJ_DEMO_EDGE_TLS_IDENTITY_FILE` | PKCS12 with one private key entry and a certificate valid for IP address `127.0.0.1` |
| `WJ_DEMO_EDGE_TLS_PASSWORD_FILE` | PKCS12 password as exactly 64 lowercase hexadecimal characters, without a newline |
| `WJ_DEMO_EDGE_TLS_TRUST_FILE` | X.509 certificate trusted by the local HTTPS probe |

The Edge health check uses the configured certificate to verify HTTPS and
route isolation on loopback. The demo server's own health check verifies
database readiness. The demo PostgreSQL service uses `unless-stopped`,
matching the demo server, so both can recover after Docker restarts.

### Local HTTPS validation on 2026-12-11

The Edge, demo server and PostgreSQL passed their health checks. The Edge
negotiated TLS 1.3 and reached the demo server through the internal transit
network. No host ports were published.

| Request to `/api/demo/v1/session` | Result |
| --- | --- |
| `POST` | `201 Created` with a `Secure`, `HttpOnly`, `SameSite=Strict` cookie |
| `GET` with the session cookie | `200 OK` with the same workspace ID |
| `DELETE` with the session cookie | `204 No Content` with the cookie cleared |
| `GET` with the revoked credential | `401 Unauthorized` |

A read-only PostgreSQL query confirmed that the test session was revoked.
The temporary client was removed after the check, and the existing
containers retained their IDs, images, states, networks and port bindings.

## Implementation boundaries

This foundation does not expose a public endpoint or provision
operational workspace data yet.

Before public availability, implement and validate:

- Dedicated demo runtime and database configuration.
- Abuse protection and admission rate limiting.
- Workspace-scoped operational persistence and authorization.
- Secure browser delivery of temporary credentials.
- Workspace provisioning, cleanup and resource quotas.
- Gateway routing and rejection of cross-environment credentials.
- End-to-end visitor isolation tests.
- Premium dashboard and functional operational modules.
- Simulated GPS tracking on real geographic routes.

The active-session limit controls credential admission only. It does
not yet limit retained historical rows or allocated workspace resources.

The demonstration page remains informational until the actual isolated
environment is ready.

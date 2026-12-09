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

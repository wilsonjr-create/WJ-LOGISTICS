# Real Browser HTTPS Integration

## Validation record

Validated on December 9, 2026, against application checkpoint
`be635823de69160945bd02377c834cce6e305723`.

This record describes an executed local integration test, not a public
deployment or a production security certification.

## Validated environment

- Eclipse Temurin Java 25 LTS.
- Spring Boot 4.2.0 and Spring Cloud 2026.0.0.
- API Gateway, Identity Service and Operations Service.
- Two independent PostgreSQL 17 databases.
- Five isolated Docker Compose containers.
- React, TypeScript and Vite frontend.
- Playwright Chromium with certificate validation enabled.

The gateway was bound to the local loopback interface. Internal services
and databases were not published directly.

The local gateway probe negotiated TLS 1.3. The browser test used
HTTPS on both the frontend and gateway without bypassing certificate
validation.

## Observed integration results

| Check                                | Observed result |
| ------------------------------------ | --------------- |
| CSRF challenge                       | HTTP 200        |
| Anonymous operations access          | HTTP 401        |
| Missing CSRF token                   | HTTP 403        |
| Invalid credentials through login UI | HTTP 401        |
| Successful premium workspace login   | HTTP 200        |
| Authenticated operations request     | HTTP 200        |
| Explicit session refresh             | HTTP 200        |
| Refresh token rotation               | Passed          |
| Cross-tab session invalidation       | Passed          |
| Logout through login UI              | HTTP 204        |
| Refresh after logout                 | HTTP 401        |

The test used a private synthetic operator with the MANAGER role.
Its password was protected by the application's BCrypt cost-12 encoder.

The authenticated operations request used a real bearer token through
the browser test harness. It did not represent an implemented fleet UI.

## Browser security

- Secure browser context and Web Locks were available.
- Initial navigation did not initiate authentication requests.
- Invalid credentials produced a localized Portuguese error.
- The password input was cleared after submission.
- The observed refresh cookie was Secure, HttpOnly and SameSite=Lax.
- No tested password or token values appeared in JavaScript-accessible
  browser storage.
- The persistent session journal contained coordination metadata only.
- Explicit refresh used the real session module in a second tab.
- Logout invalidated the tested session in the other tab.

## Persistence evidence

The browser test created one refresh token family and two token records.

One refresh token was consumed during rotation. One family was revoked
during logout. No unrevoked refresh token families remained after the
test.

These assertions were verified directly against PostgreSQL.

## Local TLS boundaries

The test temporarily trusted a locally generated development certificate
in the current Windows user's certificate store.

The temporary trust entry was removed when the test finished.
The local HTTPS frontend was stopped. The backend containers remained
available for subsequent integration work.

Private keys, database passwords, operator credentials, raw tokens and
keystore files are excluded from this documentation and must remain
outside version control.

Production TLS termination and certificate lifecycle management require
a separate deployment configuration.

## Reproduction requirements

A reproduction requires the validated Java 25 container images, an
isolated Compose project, the local TLS certificate and matching
keystore, a privately provisioned test operator and the installed
frontend dependencies.

The frontend and gateway origins must match the configured CORS policy.
The browser must trust the development certificate without disabling
certificate validation.

Exercise the real login UI, authenticated operations request, explicit
refresh through the session module, logout, cross-tab invalidation and
the persisted token lifecycle.

The original integration harness and execution report were generated
outside the repository. A version-controlled integration runner and
automated CI execution remain future work.

## Remaining implementation boundaries

- Automatic session bootstrap and proactive renewal.
- Public isolated recruiter demonstration.
- Operational dashboard and authenticated fleet UI.
- Production deployment and monitoring.
- Automated real HTTPS integration execution in CI.

The existing synthetic unit and browser regression suites remain
independent of this local real-backend integration validation.

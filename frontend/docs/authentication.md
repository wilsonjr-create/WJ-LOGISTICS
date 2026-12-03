# Frontend Authentication Architecture

## HTTP transport

The authentication API uses the existing Identity Service contract
through the HTTPS API Gateway.

The transport requires an HTTPS origin, rejects external request
destinations and redirects, applies a bounded request timeout,
and normalizes HTTP and network failures.

Browser requests use credentials inclusion for server-managed
cookies. Authentication requests are not automatically retried.

## Identity endpoints

| Method | Endpoint               | Purpose                    |
| ------ | ---------------------- | -------------------------- |
| GET    | `/api/v1/auth/csrf`    | Obtain a CSRF challenge    |
| POST   | `/api/v1/auth/login`   | Authenticate credentials   |
| POST   | `/api/v1/auth/refresh` | Rotate a refresh session   |
| POST   | `/api/v1/auth/logout`  | Revoke the refresh session |

Authentication responses are validated before being returned to
the session management layer.

## Security boundaries

- Access tokens must remain in application memory.
- Refresh tokens are managed by the backend through HttpOnly cookies.
- CSRF challenges must not be persisted in browser storage.
- Authentication mutations must not be automatically retried.
- Refresh operations must be coordinated across concurrent callers
  and browser tabs before the adapter is connected to the application.
- Frontend role information is for presentation, not authorization.
- The backend remains responsible for access control.
- TLS certificate verification must never be disabled.

## Public demonstration

Public demonstration access is separate from administrative access.
No administrative password or permanent privileged token may be
embedded in the frontend.

Demo provisioning, session isolation, expiration and abuse controls
require backend implementation before public exposure.

## Current checkpoint

This checkpoint implements the HTTP transport and typed API adapter.

Automated tests use synthetic responses and mocked network requests.
The adapter is not yet connected to the application UI.

Real HTTPS browser integration, session orchestration, the login
interface and public demonstration provisioning remain pending.

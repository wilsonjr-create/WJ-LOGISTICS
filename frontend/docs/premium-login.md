# Premium Secure Workspace

The secure entry experience is available at `/login`.

The workspace shares the institutional visual identity, optimized local
photography, language preference and native navigation.

English, Portuguese and Spanish are supported for the login interface
and safe authentication messages. Only the language preference is
persisted by the presentation layer.

## Access paths

- Home returns to the institutional website.
- Explore Live Demo opens the demonstration availability page.
- Secure Workspace uses the actual authentication API and coordinated
  browser session manager.

No public administrative credentials, fake authenticated users or
company registration workflows are provided.

## API configuration

`VITE_API_BASE_URL` configures the approved HTTPS gateway origin.
The local default is `https://localhost:8080`.

The browser must support secure-context Web Locks and the session
coordination journal. Backend authorization remains authoritative.

## Session behavior

Authentication is explicitly initiated by the operator and is not
automatically retried. Password input is cleared after submission.

The original authentication controller, reactive session management,
CSRF flow, session coordination and API contracts remain unchanged.

Successful authentication exposes basic identity and explicit sign-out
until the operational dashboard is implemented.

## Validation boundaries

Component tests use synthetic API responses. Chromium tests exercise
the real presentation and navigation without provisioning real users.

Real browser HTTPS integration has been validated against the local
Java 25 microservices environment, including explicit refresh rotation
and cross-tab session invalidation.

See [Real Browser HTTPS Integration](real-browser-https-integration.md)
for the observed results and validation boundaries.

Automatic session bootstrap, proactive renewal, isolated demo
provisioning and the operational dashboard remain pending.

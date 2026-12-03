# Premium Login Interface

The premium entry experience is available at `/login`.

The existing foundation route remains unchanged until the
authentication integration checkpoint is complete.

## Access paths

- Explore Live Demo is visibly unavailable until isolated visitor
  provisioning is implemented.
- Secure Workspace uses the actual authentication API and coordinated
  browser session manager.

There are no public administrative credentials or fake authenticated
users in the production interface.

## API configuration

`VITE_API_BASE_URL` configures the HTTPS gateway origin.

The local default is `https://localhost:8080`. Deployment must provide
its approved gateway origin and trusted TLS certificate.

The browser must support secure-context Web Locks and the session
coordination journal. Backend authorization remains authoritative.

## Session behavior

Login is explicitly initiated by the operator. Authentication is not
automatically retried. Password input is cleared after submission.

The UI subscribes to the reactive session store. Successful login
shows only basic authenticated identity and a sign-out action until
the actual dashboard is implemented.

Automatic session bootstrap, proactive renewal and real browser
HTTPS integration remain pending.

## Validation boundaries

Component tests use synthetic API responses. Chromium tests exercise
the real interface without contacting the authentication backend.

The local institutional raster artwork is optional during this
checkpoint. The existing vector lockup is the fallback.

The final application entry route, public demonstration provisioning,
internationalization and operational dashboard remain pending.

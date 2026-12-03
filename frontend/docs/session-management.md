# Secure Session Management

## In-memory state

The session manager owns the access token in application memory.
Public snapshots expose user identity and expiration metadata,
but not the access token or login credentials.

An expired access token is never returned by the token accessor.

The authenticated snapshot records the last established session.
Consumers must use the expiration metadata and token accessor
before performing protected operations.

## Authentication coordination

All login, refresh and logout mutations execute inside a shared
exclusive Web Lock.

The lock name is stable across application instances within the
same browser origin and storage partition.

Concurrent refresh requests within a single manager share one
in-flight operation.

Other conflicting operations are rejected explicitly.

Each authentication operation obtains a fresh CSRF challenge
inside the lock before contacting the mutation endpoint.

Unsupported browsers fail closed rather than falling back to
an uncoordinated refresh implementation.

## Failure handling

Authentication failures clear the local access token.

An uncertain state blocks further refresh attempts in the same
manager until an explicit successful login or logout.

A failed logout is not presented as a confirmed server-side logout.

This conservative baseline does not yet distinguish every
definitive HTTP rejection from an ambiguous transport failure.

## Remaining security boundaries

Web Locks coordinate participating clients within one origin.
They do not provide distributed locking across browsers or devices.

After an ambiguous network failure, the server may have processed
a refresh even though the browser did not receive its response.

The recovery flag is local to this manager. Cross-tab invalidation
and uncertainty propagation must be implemented before UI activation.

A full reload creates a new manager and does not retain that flag.

The browser runtime adapter has not yet been verified through
a real multi-tab HTTPS integration test.

React subscriptions, proactive expiration handling, route guards,
cross-tab logout propagation and the public demo are pending.

No access tokens, refresh tokens or passwords may be written to
localStorage, sessionStorage or IndexedDB.

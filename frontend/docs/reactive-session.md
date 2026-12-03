# Reactive Session Lifecycle

## React integration

The external session store provides stable snapshots and subscriptions
for React through `useSyncExternalStore`.

The store owns no additional copy of the access token. The underlying
session manager remains responsible for token ownership.

The store publishes login, refresh and logout transitions and removes
its browser event subscriptions when the last consumer unmounts.

## Invalidation

Observed generation changes, terminal journal states and unreadable
coordination records invalidate established local memory sessions.

The same-generation pending state temporarily withholds access while
a coordinated refresh is in progress.

A previous access token cannot be restored merely by returning the
journal to its earlier ready state after terminal invalidation.

## Expiration

The reactive store schedules a notification when the local access
token expires. It does not automatically retry authentication.

The token accessor independently enforces expiration.

Automatic session renewal, request orchestration and error-specific
recovery remain separate integration concerns.

## Security limitations

Browser event delivery can be delayed, including while tabs are
suspended. The journal and token accessor must still be checked before
protected API requests.

Client-side invalidation cannot revoke an already issued server JWT.

This implementation has not yet been connected to the main application.
The React integration tests use synthetic session responses.

Real HTTPS integration, real multi-tab authentication verification,
login UI and public demonstration provisioning remain pending.

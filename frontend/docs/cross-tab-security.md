# Cross-Tab Session Security

## Coordination model

The coordinated session adapter extends the in-memory SessionManager.
All participating login, refresh and logout mutations must execute
inside the same exclusive Web Lock.

A shared browser journal records a generation identifier and one of
four coordination states:

- `ready`: the previous mutation completed successfully.
- `pending`: a cookie mutation has started but is not confirmed.
- `uncertain`: the mutation failed or its outcome is ambiguous.
- `signed-out`: logout completed successfully.

The pending state is recorded before dispatching the mutation.
A new manager cannot automatically refresh a pending, uncertain
or signed-out session.

## Storage policy

The journal contains coordination metadata only.

It never stores access tokens, refresh tokens, passwords, user
identifiers, email addresses or CSRF challenges.

The journal is not proof of authentication or authorization.
Browser storage is not a trusted security authority.

## Generation boundaries

Explicit login and logout create new generation identifiers.
Successful refreshes preserve the current generation.

Previously authenticated managers cannot expose their old access
token when the journal is missing, unreadable, not ready or belongs
to a different generation.

A stale manager cannot silently refresh into a different account
or revoke the replacement session using its old generation.

## Conservative failure handling

Authentication mutations are not automatically retried.

Ambiguous mutation outcomes block further refreshes until explicit
recovery. If a tab disappears during a mutation, the persisted pending
record provides a conservative recovery boundary.

A failed journal write prevents the corresponding access token from
being established locally.

## Limitations and integration requirements

The adapter is not yet connected to the React application.

Journal checks occur when snapshots and access tokens are requested.
Observed terminal invalidation clears established access tokens from
the local manager. A pending refresh in the same generation only
withholds access temporarily.

The reactive session adapter subscribes to relevant browser storage,
focus and visibility events. It also publishes local expiration.
Actual application wiring and real browser verification remain pending.

The design coordinates participating tabs sharing one browser origin
and storage partition. It does not provide distributed coordination.

Clearing browser storage, changing origins, browser crashes and
storage availability can affect the guarantees of client coordination.

Different origins can potentially share backend cookies without
sharing the same Web Lock namespace. Production must establish
one canonical application origin.

An already issued server-side JWT may remain valid until expiration.
The backend remains responsible for access control and revocation policy.

Automated tests in this checkpoint use simulated APIs and a shared
in-memory storage implementation. Real multi-tab browser tests and
end-to-end HTTPS authentication remain required before deployment.

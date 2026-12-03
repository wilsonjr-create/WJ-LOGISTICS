import type { AuthApi } from './authApi';
import type { AuthenticationResponse, LoginCredentials, UserRole } from './authContracts';
import type { SessionLock } from './sessionLock';

export interface SessionUser {
  readonly userId: string;
  readonly fullName: string;
  readonly email: string;
  readonly role: UserRole;
}

export type SessionSnapshot =
  | { readonly status: 'anonymous' }
  | { readonly status: 'authenticating' }
  | { readonly status: 'refreshing' }
  | { readonly status: 'signing-out' }
  | { readonly status: 'uncertain' }
  | {
      readonly status: 'authenticated';
      readonly user: SessionUser;
      readonly expiresAt: number;
    };

interface MemorySession {
  readonly accessToken: string;
  readonly user: SessionUser;
  readonly expiresAt: number;
}

interface SessionManagerOptions {
  api: AuthApi;
  lock: SessionLock;
  now?: () => number;
}

export class SessionBusyError extends Error {
  constructor() {
    super('Another authentication operation is in progress.');
    this.name = 'SessionBusyError';
  }
}

export class SessionRecoveryRequiredError extends Error {
  constructor() {
    super('Explicit authentication is required to recover the session.');
    this.name = 'SessionRecoveryRequiredError';
  }
}

export function createSessionManager({ api, lock, now = Date.now }: SessionManagerOptions) {
  let session: MemorySession | null = null;
  let snapshot: SessionSnapshot = { status: 'anonymous' };
  let activeOperation: Promise<void> | null = null;
  let activeKind: 'login' | 'refresh' | 'logout' | null = null;
  let recoveryRequired = false;

  function getSnapshot(): SessionSnapshot {
    return snapshot;
  }

  function getAccessToken(): string | null {
    if (snapshot.status !== 'authenticated' || session === null || session.expiresAt <= now()) {
      return null;
    }

    return session.accessToken;
  }

  function establish(response: AuthenticationResponse): void {
    const user: SessionUser = Object.freeze({
      userId: response.userId,
      fullName: response.fullName,
      email: response.email,
      role: response.role,
    });

    session = {
      accessToken: response.accessToken,
      user,
      expiresAt: now() + response.expiresIn * 1000,
    };

    recoveryRequired = false;

    snapshot = Object.freeze({
      status: 'authenticated',
      user,
      expiresAt: session.expiresAt,
    });
  }

  function clear(status: 'anonymous' | 'uncertain'): void {
    session = null;
    snapshot = Object.freeze({ status });
  }

  function invalidate(status: 'anonymous' | 'uncertain'): void {
    if (snapshot.status === 'authenticated') {
      recoveryRequired = true;
      clear(status);
    }
  }

  function start(
    kind: 'login' | 'refresh' | 'logout',
    operation: () => Promise<void>,
  ): Promise<void> {
    if (activeOperation !== null) {
      if (kind === 'refresh' && activeKind === 'refresh') {
        return activeOperation;
      }

      return Promise.reject(new SessionBusyError());
    }

    if (kind === 'refresh' && recoveryRequired) {
      return Promise.reject(new SessionRecoveryRequiredError());
    }

    activeKind = kind;

    snapshot = {
      status:
        kind === 'login' ? 'authenticating' : kind === 'refresh' ? 'refreshing' : 'signing-out',
    };

    session = null;

    const work = Promise.resolve()
      .then(() => lock(operation))
      .catch((error: unknown) => {
        recoveryRequired = true;
        clear('uncertain');
        throw error;
      })
      .finally(() => {
        activeOperation = null;
        activeKind = null;
      });

    activeOperation = work;

    return work;
  }

  function login(credentials: LoginCredentials): Promise<void> {
    return start('login', async () => {
      const challenge = await api.getCsrf();

      const response = await api.login(credentials, challenge.token);

      establish(response);
    });
  }

  function refresh(): Promise<void> {
    return start('refresh', async () => {
      const challenge = await api.getCsrf();

      const response = await api.refresh(challenge.token);

      establish(response);
    });
  }

  function logout(): Promise<void> {
    return start('logout', async () => {
      const challenge = await api.getCsrf();

      await api.logout(challenge.token);

      recoveryRequired = false;
      clear('anonymous');
    });
  }

  return {
    getSnapshot,
    getAccessToken,
    invalidate,
    login,
    refresh,
    logout,
  };
}

export type SessionManager = ReturnType<typeof createSessionManager>;

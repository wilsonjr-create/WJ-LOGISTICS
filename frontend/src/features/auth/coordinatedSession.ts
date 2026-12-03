import type { AuthApi } from './authApi';
import type { LoginCredentials } from './authContracts';
import type { SessionJournal } from './sessionJournal';
import { createSessionManager, SessionRecoveryRequiredError } from './sessionManager';
import type { SessionSnapshot } from './sessionManager';
import type { SessionLock } from './sessionLock';

interface CoordinatedSessionOptions {
  api: AuthApi;
  lock: SessionLock;
  journal: SessionJournal;
  newGeneration?: () => string;
  now?: () => number;
}

type Mutation = 'login' | 'refresh' | 'logout';

const uncertain: SessionSnapshot = Object.freeze({
  status: 'uncertain',
});

export function createCoordinatedSession({
  api,
  lock,
  journal,
  newGeneration = () => globalThis.crypto.randomUUID(),
  now = Date.now,
}: CoordinatedSessionOptions) {
  let acceptedGeneration: string | null = null;

  async function mutate<T>(kind: Mutation, operation: () => Promise<T>): Promise<T> {
    // The underlying SessionManager invokes this inside the shared lock.
    const current = journal.read();

    if (
      kind !== 'login' &&
      acceptedGeneration !== null &&
      current?.generation !== acceptedGeneration
    ) {
      throw new SessionRecoveryRequiredError();
    }

    if (kind === 'refresh' && current !== null && current.status !== 'ready') {
      throw new SessionRecoveryRequiredError();
    }

    const generation =
      kind === 'refresh' && current !== null ? current.generation : newGeneration();

    // Persist the intent before dispatching a cookie mutation.
    // If the tab disappears, another tab sees an unresolved operation.
    journal.write({
      generation,
      status: 'pending',
    });

    acceptedGeneration = generation;

    try {
      const response = await operation();

      journal.write({
        generation,
        status: kind === 'logout' ? 'signed-out' : 'ready',
      });

      return response;
    } catch (error) {
      // An ambiguous outcome must prevent another automatic refresh.
      journal.write({
        generation,
        status: 'uncertain',
      });

      throw error;
    }
  }

  const guardedApi: AuthApi = {
    getCsrf: () => api.getCsrf(),

    login: (credentials, csrfToken) => mutate('login', () => api.login(credentials, csrfToken)),

    refresh: (csrfToken) => mutate('refresh', () => api.refresh(csrfToken)),

    logout: (csrfToken) => mutate('logout', () => api.logout(csrfToken)),
  };

  const manager = createSessionManager({
    api: guardedApi,
    lock,
    now,
  });

  function getSnapshot(): SessionSnapshot {
    const snapshot = manager.getSnapshot();

    if (snapshot.status !== 'authenticated') {
      return snapshot;
    }

    try {
      const current = journal.read();

      if (current === null) {
        manager.invalidate('uncertain');
        return manager.getSnapshot();
      }

      if (current.generation !== acceptedGeneration || current.status === 'signed-out') {
        manager.invalidate('anonymous');
        return manager.getSnapshot();
      }

      if (current.status === 'pending') {
        return uncertain;
      }

      if (current.status === 'uncertain') {
        manager.invalidate('uncertain');
        return manager.getSnapshot();
      }

      return snapshot;
    } catch {
      manager.invalidate('uncertain');
      return manager.getSnapshot();
    }
  }

  function getAccessToken(): string | null {
    if (getSnapshot().status !== 'authenticated') {
      return null;
    }

    return manager.getAccessToken();
  }

  function login(credentials: LoginCredentials): Promise<void> {
    return manager.login(credentials);
  }

  return {
    getSnapshot,
    getAccessToken,
    login,
    refresh: () => {
      getSnapshot();
      return manager.refresh();
    },
    logout: manager.logout,
  };
}

export type CoordinatedSession = ReturnType<typeof createCoordinatedSession>;

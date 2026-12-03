import type { LoginCredentials } from './authContracts';
import type { CoordinatedSession } from './coordinatedSession';
import { SESSION_JOURNAL_KEY } from './sessionJournal';
import type { SessionSnapshot } from './sessionManager';

const expiredSnapshot: SessionSnapshot = Object.freeze({
  status: 'uncertain',
});

export interface SessionSignalSource {
  subscribe(listener: () => void): () => void;
}

export function createBrowserSessionSignals(): SessionSignalSource {
  return {
    subscribe(listener) {
      function onStorage(event: StorageEvent): void {
        if (event.key === SESSION_JOURNAL_KEY || event.key === null) {
          listener();
        }
      }

      globalThis.addEventListener('storage', onStorage);
      globalThis.addEventListener('focus', listener);
      globalThis.document.addEventListener('visibilitychange', listener);

      return () => {
        globalThis.removeEventListener('storage', onStorage);
        globalThis.removeEventListener('focus', listener);
        globalThis.document.removeEventListener('visibilitychange', listener);
      };
    },
  };
}

interface ReactiveSessionOptions {
  session: CoordinatedSession;
  signals: SessionSignalSource;
  now?: () => number;
}

export function createReactiveSession({
  session,
  signals,
  now = Date.now,
}: ReactiveSessionOptions) {
  const listeners = new Set<() => void>();

  let stopSignals: (() => void) | undefined;
  let expirationTimer: ReturnType<typeof setTimeout> | undefined;

  function readSnapshot(): SessionSnapshot {
    const snapshot = session.getSnapshot();

    if (snapshot.status === 'authenticated' && snapshot.expiresAt <= now()) {
      return expiredSnapshot;
    }

    return snapshot;
  }

  let cachedSnapshot = readSnapshot();

  function cancelExpiration(): void {
    if (expirationTimer !== undefined) {
      clearTimeout(expirationTimer);
      expirationTimer = undefined;
    }
  }

  function scheduleExpiration(): void {
    cancelExpiration();

    if (listeners.size === 0 || cachedSnapshot.status !== 'authenticated') {
      return;
    }

    const delay = Math.max(1, Math.min(cachedSnapshot.expiresAt - now(), 2147483647));

    expirationTimer = setTimeout(reconcile, delay);
  }

  function reconcile(): void {
    const next = readSnapshot();
    const changed = next !== cachedSnapshot;

    cachedSnapshot = next;

    scheduleExpiration();

    if (changed) {
      for (const listener of [...listeners]) {
        listener();
      }
    }
  }

  function getSnapshot(): SessionSnapshot {
    cachedSnapshot = readSnapshot();
    return cachedSnapshot;
  }

  function subscribe(listener: () => void): () => void {
    listeners.add(listener);

    if (listeners.size === 1) {
      stopSignals = signals.subscribe(reconcile);
    }

    reconcile();

    return () => {
      listeners.delete(listener);

      if (listeners.size === 0) {
        stopSignals?.();
        stopSignals = undefined;
        cancelExpiration();
      }
    };
  }

  async function run(operation: () => Promise<void>): Promise<void> {
    const result = operation();

    try {
      reconcile();
      await result;
    } finally {
      reconcile();
    }
  }

  return {
    getSnapshot,
    subscribe,
    getAccessToken: () => session.getAccessToken(),
    login: (credentials: LoginCredentials) => run(() => session.login(credentials)),
    refresh: () => run(() => session.refresh()),
    logout: () => run(() => session.logout()),
  };
}

export type ReactiveSession = ReturnType<typeof createReactiveSession>;

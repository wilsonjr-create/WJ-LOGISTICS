import { afterEach, describe, expect, it, vi } from 'vitest';
import type { AuthApi } from './authApi';
import type { AuthenticationResponse } from './authContracts';
import { createCoordinatedSession } from './coordinatedSession';
import { createBrowserSessionSignals, createReactiveSession } from './reactiveSession';
import { createSessionJournal, SESSION_JOURNAL_KEY } from './sessionJournal';

const response: AuthenticationResponse = {
  accessToken: 'synthetic-access-token',
  tokenType: 'Bearer',
  expiresIn: 900,
  userId: '00000000-0000-4000-8000-000000000001',
  fullName: 'Test Operator',
  email: 'operator@example.test',
  role: 'ADMIN',
};

const credentials = {
  email: 'operator@example.test',
  password: 'synthetic-password',
};

function fixture() {
  let raw: string | null = null;
  let generation = 0;

  const listeners = new Set<() => void>();

  const storage = {
    getItem: () => raw,
    setItem: (_key: string, value: string) => {
      raw = value;
    },
  };

  const journal = createSessionJournal(storage);

  const signals = {
    subscribe: vi.fn((listener: () => void) => {
      listeners.add(listener);

      return () => {
        listeners.delete(listener);
      };
    }),
  };

  function tab() {
    const api = {
      getCsrf: vi.fn<AuthApi['getCsrf']>().mockResolvedValue({
        headerName: 'X-XSRF-TOKEN',
        token: 'synthetic-csrf',
      }),
      login: vi.fn<AuthApi['login']>().mockResolvedValue(response),
      refresh: vi.fn<AuthApi['refresh']>().mockResolvedValue(response),
      logout: vi.fn<AuthApi['logout']>().mockResolvedValue(undefined),
    };

    const session = createCoordinatedSession({
      api,
      journal,
      lock: (operation) => operation(),
      newGeneration: () => `generation-${++generation}`,
    });

    return {
      api,
      session,
      store: createReactiveSession({
        session,
        signals,
      }),
    };
  }

  return {
    tab,
    journal,
    signals,
    listeners,
    emit: () => {
      for (const listener of [...listeners]) {
        listener();
      }
    },
  };
}

afterEach(() => {
  vi.useRealTimers();
});

describe('reactive session lifecycle', () => {
  it('provides a stable anonymous snapshot', () => {
    const { tab } = fixture();
    const { store } = tab();

    expect(store.getSnapshot()).toEqual({ status: 'anonymous' });
    expect(store.getSnapshot()).toBe(store.getSnapshot());
    expect(store.getAccessToken()).toBeNull();
  });

  it('publishes authenticating and authenticated states', async () => {
    const { tab } = fixture();
    const { store } = tab();
    const states: string[] = [];

    const unsubscribe = store.subscribe(() => {
      states.push(store.getSnapshot().status);
    });

    try {
      await store.login(credentials);

      expect(states).toEqual(['authenticating', 'authenticated']);

      expect(store.getAccessToken()).toBe(response.accessToken);
    } finally {
      unsubscribe();
    }
  });

  it('publishes refreshing and authenticated states', async () => {
    const { tab } = fixture();
    const { store } = tab();
    const listener = vi.fn();

    const unsubscribe = store.subscribe(listener);

    try {
      await store.refresh();

      expect(listener).toHaveBeenCalledTimes(2);
      expect(store.getSnapshot().status).toBe('authenticated');
    } finally {
      unsubscribe();
    }
  });

  it('publishes signing-out and anonymous states', async () => {
    const { tab } = fixture();
    const { store } = tab();

    await store.login(credentials);

    const states: string[] = [];

    const unsubscribe = store.subscribe(() => {
      states.push(store.getSnapshot().status);
    });

    try {
      await store.logout();

      expect(states).toEqual(['signing-out', 'anonymous']);
      expect(store.getAccessToken()).toBeNull();
    } finally {
      unsubscribe();
    }
  });

  it('notifies subscribers when an operation fails', async () => {
    const { tab } = fixture();
    const { store, api } = tab();

    api.login.mockRejectedValueOnce(new Error('synthetic failure'));

    const listener = vi.fn();
    const unsubscribe = store.subscribe(listener);

    try {
      await expect(store.login(credentials)).rejects.toThrow();

      expect(listener).toHaveBeenCalledTimes(2);
      expect(store.getSnapshot().status).toBe('uncertain');
      expect(store.getAccessToken()).toBeNull();
    } finally {
      unsubscribe();
    }
  });

  it('reconciles another tab logout through shared signals', async () => {
    const { tab, emit } = fixture();
    const first = tab();
    const second = tab();

    await first.store.login(credentials);
    await second.store.refresh();

    const listener = vi.fn();
    const unsubscribe = second.store.subscribe(listener);

    try {
      await first.store.logout();

      emit();

      expect(listener).toHaveBeenCalledTimes(1);
      expect(second.store.getSnapshot().status).toBe('anonymous');
      expect(second.store.getAccessToken()).toBeNull();
    } finally {
      unsubscribe();
    }
  });

  it('does not notify subscribers for an unchanged snapshot', () => {
    const { tab, emit } = fixture();
    const { store } = tab();

    const listener = vi.fn();
    const unsubscribe = store.subscribe(listener);

    try {
      emit();
      emit();

      expect(listener).not.toHaveBeenCalled();
    } finally {
      unsubscribe();
    }
  });

  it('shares the signal subscription between listeners', () => {
    const { tab, signals, listeners } = fixture();
    const { store } = tab();

    const first = store.subscribe(vi.fn());
    const second = store.subscribe(vi.fn());

    expect(signals.subscribe).toHaveBeenCalledTimes(1);
    expect(listeners.size).toBe(1);

    first();

    expect(listeners.size).toBe(1);

    second();

    expect(listeners.size).toBe(0);
  });

  it('publishes expiration without attempting an automatic refresh', async () => {
    vi.useFakeTimers();
    vi.setSystemTime(1000000);

    const { tab } = fixture();
    const { store, api } = tab();

    await store.login(credentials);

    const listener = vi.fn();
    const unsubscribe = store.subscribe(listener);

    try {
      await vi.advanceTimersByTimeAsync(899999);

      expect(store.getSnapshot().status).toBe('authenticated');

      await vi.advanceTimersByTimeAsync(1);

      expect(listener).toHaveBeenCalledTimes(1);
      expect(store.getSnapshot().status).toBe('uncertain');
      expect(store.getAccessToken()).toBeNull();
      expect(api.refresh).not.toHaveBeenCalled();
    } finally {
      unsubscribe();
    }
  });

  it('cancels the expiration timer when the last subscriber leaves', async () => {
    vi.useFakeTimers();

    const { tab } = fixture();
    const { store } = tab();

    await store.login(credentials);

    const listener = vi.fn();
    const unsubscribe = store.subscribe(listener);

    unsubscribe();

    expect(vi.getTimerCount()).toBe(0);

    await vi.advanceTimersByTimeAsync(900000);

    expect(listener).not.toHaveBeenCalled();
    expect(store.getAccessToken()).toBeNull();
  });

  it('can read expiration without an active subscription', async () => {
    vi.useFakeTimers();

    const { tab } = fixture();
    const { store } = tab();

    await store.login(credentials);
    await vi.advanceTimersByTimeAsync(900000);

    expect(store.getSnapshot().status).toBe('uncertain');
  });
});

describe('browser session signals', () => {
  it('observes relevant storage changes and removes listeners', () => {
    const listener = vi.fn();

    const unsubscribe = createBrowserSessionSignals().subscribe(listener);

    try {
      globalThis.dispatchEvent(
        new StorageEvent('storage', {
          key: 'unrelated-key',
        }),
      );

      expect(listener).not.toHaveBeenCalled();

      globalThis.dispatchEvent(
        new StorageEvent('storage', {
          key: SESSION_JOURNAL_KEY,
        }),
      );

      globalThis.dispatchEvent(new StorageEvent('storage', { key: null }));

      globalThis.dispatchEvent(new Event('focus'));

      document.dispatchEvent(new Event('visibilitychange'));

      expect(listener).toHaveBeenCalledTimes(4);
    } finally {
      unsubscribe();
    }

    globalThis.dispatchEvent(new Event('focus'));

    expect(listener).toHaveBeenCalledTimes(4);
  });
});

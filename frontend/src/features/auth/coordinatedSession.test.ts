import { describe, expect, it, vi } from 'vitest';
import type { AuthApi } from './authApi';
import type { AuthenticationResponse } from './authContracts';
import { ApiError } from '../../shared/api/ApiError';
import { createCoordinatedSession } from './coordinatedSession';
import { createSessionJournal, SessionJournalError } from './sessionJournal';
import type { JournalStorage } from './sessionJournal';
import type { SessionLock } from './sessionLock';
import { SessionRecoveryRequiredError } from './sessionManager';

const authentication: AuthenticationResponse = {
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
  let tail: Promise<unknown> = Promise.resolve();

  const storage: JournalStorage = {
    getItem: vi.fn(() => raw),
    setItem: vi.fn((_key, value) => {
      raw = value;
    }),
  };

  const journal = createSessionJournal(storage);

  const lock: SessionLock = <T>(operation: () => Promise<T>): Promise<T> => {
    const result = tail.then(operation);

    tail = result.catch(() => undefined);

    return result;
  };

  function tab() {
    const api = {
      getCsrf: vi.fn<AuthApi['getCsrf']>().mockResolvedValue({
        headerName: 'X-XSRF-TOKEN',
        token: 'synthetic-csrf-token',
      }),
      login: vi.fn<AuthApi['login']>().mockResolvedValue(authentication),
      refresh: vi.fn<AuthApi['refresh']>().mockResolvedValue(authentication),
      logout: vi.fn<AuthApi['logout']>().mockResolvedValue(undefined),
    };

    const session = createCoordinatedSession({
      api,
      lock,
      journal: createSessionJournal(storage),
      newGeneration: () => `generation-${++generation}`,
      now: () => 1000000,
    });

    return { api, session };
  }

  return {
    tab,
    journal,
    storage,
    clearJournal: () => {
      raw = null;
    },
  };
}

describe('cross-tab session security', () => {
  it('starts anonymous without network mutations', () => {
    const { tab, journal } = fixture();
    const first = tab();

    expect(first.session.getSnapshot()).toEqual({
      status: 'anonymous',
    });

    expect(first.session.getAccessToken()).toBeNull();
    expect(journal.read()).toBeNull();
    expect(first.api.login).not.toHaveBeenCalled();
  });

  it('records the mutation intent before login reaches the API', async () => {
    const { tab, journal } = fixture();
    const first = tab();

    first.api.login.mockImplementationOnce(async () => {
      expect(journal.read()).toEqual({
        generation: 'generation-1',
        status: 'pending',
      });

      return authentication;
    });

    await first.session.login(credentials);

    expect(journal.read()).toEqual({
      generation: 'generation-1',
      status: 'ready',
    });

    expect(first.session.getAccessToken()).toBe(authentication.accessToken);
  });

  it('supports bootstrap from a server-managed refresh cookie', async () => {
    const { tab, journal } = fixture();
    const first = tab();

    await first.session.refresh();

    expect(first.session.getSnapshot().status).toBe('authenticated');
    expect(journal.read()?.status).toBe('ready');
  });

  it('preserves the session generation across successful refreshes', async () => {
    const { tab, journal } = fixture();
    const first = tab();
    const second = tab();

    await first.session.login(credentials);

    const initial = journal.read();

    await second.session.refresh();

    expect(journal.read()).toEqual(initial);

    expect(first.session.getAccessToken()).toBe(authentication.accessToken);

    expect(second.session.getAccessToken()).toBe(authentication.accessToken);
  });

  it('serializes refresh mutations across participating tabs', async () => {
    const { tab } = fixture();
    const first = tab();
    const second = tab();
    const events: string[] = [];

    let complete!: (response: AuthenticationResponse) => void;

    const gate = new Promise<AuthenticationResponse>((resolve) => {
      complete = resolve;
    });

    first.api.refresh.mockImplementationOnce(async () => {
      events.push('first-start');

      const response = await gate;

      events.push('first-end');

      return response;
    });

    second.api.refresh.mockImplementationOnce(async () => {
      events.push('second-start');

      return authentication;
    });

    const firstRefresh = first.session.refresh();
    const secondRefresh = second.session.refresh();

    try {
      await vi.waitFor(() => {
        expect(events).toEqual(['first-start']);
      });

      expect(second.api.refresh).not.toHaveBeenCalled();
    } finally {
      complete(authentication);

      await Promise.all([firstRefresh, secondRefresh]);
    }

    expect(events).toEqual(['first-start', 'first-end', 'second-start']);
  });

  it('invalidates access in another tab after confirmed logout', async () => {
    const { tab, journal } = fixture();
    const first = tab();
    const second = tab();

    await first.session.login(credentials);
    await second.session.refresh();

    await first.session.logout();

    expect(journal.read()?.status).toBe('signed-out');
    expect(first.session.getAccessToken()).toBeNull();
    expect(second.session.getAccessToken()).toBeNull();

    expect(second.session.getSnapshot()).toEqual({
      status: 'anonymous',
    });

    await expect(second.session.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

    expect(second.api.refresh).toHaveBeenCalledTimes(1);
  });

  it('prevents silent account adoption after login in another tab', async () => {
    const { tab } = fixture();
    const first = tab();
    const second = tab();

    await first.session.login(credentials);

    await second.session.login({
      email: 'another@example.test',
      password: 'synthetic-other-password',
    });

    expect(first.session.getAccessToken()).toBeNull();

    await expect(first.session.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

    expect(first.api.refresh).not.toHaveBeenCalled();

    await expect(first.session.logout()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

    expect(first.api.logout).not.toHaveBeenCalled();
  });

  it('blocks refresh in a new manager after explicit logout', async () => {
    const { tab } = fixture();
    const first = tab();

    await first.session.login(credentials);
    await first.session.logout();

    const reloaded = tab();

    await expect(reloaded.session.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

    expect(reloaded.api.refresh).not.toHaveBeenCalled();
  });

  it('propagates an ambiguous refresh outcome to other tabs', async () => {
    const { tab, journal } = fixture();
    const first = tab();
    const second = tab();

    await first.session.login(credentials);
    await second.session.refresh();

    first.api.refresh.mockRejectedValueOnce(new ApiError('timeout'));

    await expect(first.session.refresh()).rejects.toMatchObject({
      kind: 'timeout',
    });

    expect(journal.read()?.status).toBe('uncertain');
    expect(second.session.getAccessToken()).toBeNull();
    expect(second.session.getSnapshot().status).toBe('uncertain');

    await expect(second.session.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

    expect(second.api.refresh).toHaveBeenCalledTimes(1);
  });

  it('preserves uncertainty across manager reconstruction', async () => {
    const { tab, journal } = fixture();

    journal.write({
      generation: 'previous-generation',
      status: 'uncertain',
    });

    const reloaded = tab();

    await expect(reloaded.session.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

    expect(reloaded.api.refresh).not.toHaveBeenCalled();
  });

  it('blocks refresh after an interrupted pending mutation', async () => {
    const { tab, journal } = fixture();

    journal.write({
      generation: 'interrupted-generation',
      status: 'pending',
    });

    const reloaded = tab();

    await expect(reloaded.session.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

    expect(reloaded.api.refresh).not.toHaveBeenCalled();
  });

  it('allows explicit login to recover an unresolved journal', async () => {
    const { tab, journal } = fixture();

    journal.write({
      generation: 'interrupted-generation',
      status: 'pending',
    });

    const first = tab();

    await first.session.login(credentials);

    expect(journal.read()).toEqual({
      generation: 'generation-1',
      status: 'ready',
    });

    expect(first.session.getSnapshot().status).toBe('authenticated');
  });

  it('does not claim server logout after a network failure', async () => {
    const { tab, journal } = fixture();
    const first = tab();

    await first.session.login(credentials);

    first.api.logout.mockRejectedValueOnce(new ApiError('network'));

    await expect(first.session.logout()).rejects.toMatchObject({
      kind: 'network',
    });

    expect(journal.read()?.status).toBe('uncertain');
    expect(first.session.getAccessToken()).toBeNull();
  });

  it('withholds access while another refresh is pending', async () => {
    const { tab, journal } = fixture();
    const first = tab();
    const second = tab();

    await first.session.login(credentials);

    let complete!: (response: AuthenticationResponse) => void;

    const gate = new Promise<AuthenticationResponse>((resolve) => {
      complete = resolve;
    });

    second.api.refresh.mockReturnValueOnce(gate);

    const refreshing = second.session.refresh();

    try {
      await vi.waitFor(() => {
        expect(journal.read()?.status).toBe('pending');
      });

      expect(first.session.getAccessToken()).toBeNull();
      expect(first.session.getSnapshot().status).toBe('uncertain');
    } finally {
      complete(authentication);

      await refreshing;
    }

    expect(first.session.getAccessToken()).toBe(authentication.accessToken);
  });

  it('withholds previously issued access after journal removal', async () => {
    const { tab, clearJournal } = fixture();
    const first = tab();

    await first.session.login(credentials);

    clearJournal();

    expect(first.session.getAccessToken()).toBeNull();
    expect(first.session.getSnapshot().status).toBe('uncertain');
  });

  it('withholds access when the coordination store becomes unreadable', async () => {
    const { tab, storage } = fixture();
    const first = tab();

    await first.session.login(credentials);

    vi.mocked(storage.getItem).mockImplementation(() => {
      throw new Error('storage unavailable');
    });

    expect(first.session.getAccessToken()).toBeNull();
    expect(first.session.getSnapshot().status).toBe('uncertain');
  });

  it('never dispatches a login mutation without a durable intent', async () => {
    const { tab, storage } = fixture();
    const first = tab();

    vi.mocked(storage.setItem).mockImplementation(() => {
      throw new Error('storage unavailable');
    });

    await expect(first.session.login(credentials)).rejects.toBeInstanceOf(SessionJournalError);

    expect(first.api.login).not.toHaveBeenCalled();
    expect(first.session.getAccessToken()).toBeNull();
  });

  it('does not expose a token if completion cannot be recorded', async () => {
    const { tab, storage, journal } = fixture();
    const first = tab();

    first.api.login.mockImplementationOnce(async () => {
      vi.mocked(storage.setItem).mockImplementation(() => {
        throw new Error('storage unavailable');
      });

      return authentication;
    });

    await expect(first.session.login(credentials)).rejects.toBeInstanceOf(SessionJournalError);

    expect(journal.read()?.status).toBe('pending');
    expect(first.session.getAccessToken()).toBeNull();
  });

  it('uses a generated identifier with the default runtime factory', async () => {
    const { tab, journal } = fixture();
    const { api } = tab();

    const session = createCoordinatedSession({
      api,
      journal,
      lock: (operation) => operation(),
    });

    await session.login(credentials);

    expect(journal.read()?.generation).toMatch(/^[a-f0-9-]{36}$/);
  });
});

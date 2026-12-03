import { describe, expect, it, vi } from 'vitest';
import type { AuthApi } from './authApi';
import type { AuthenticationResponse } from './authContracts';
import { createCoordinatedSession } from './coordinatedSession';
import { createSessionJournal } from './sessionJournal';
import type { JournalRecord } from './sessionJournal';
import { createSessionManager, SessionRecoveryRequiredError } from './sessionManager';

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

  const api = {
    getCsrf: vi.fn<AuthApi['getCsrf']>().mockResolvedValue({
      headerName: 'X-XSRF-TOKEN',
      token: 'synthetic-csrf',
    }),
    login: vi.fn<AuthApi['login']>().mockResolvedValue(response),
    refresh: vi.fn<AuthApi['refresh']>().mockResolvedValue(response),
    logout: vi.fn<AuthApi['logout']>().mockResolvedValue(undefined),
  };

  const storage = {
    getItem: vi.fn(() => raw),
    setItem: (_key: string, value: string) => {
      raw = value;
    },
  };

  const journal = createSessionJournal(storage);

  const session = createCoordinatedSession({
    api,
    journal,
    lock: (operation) => operation(),
    newGeneration: () => 'original-generation',
  });

  return {
    api,
    journal,
    session,
    storage,
    clear: () => {
      raw = null;
    },
  };
}

describe('permanent local session invalidation', () => {
  it.each([
    {
      generation: 'replacement-generation',
      status: 'ready',
    },
    {
      generation: 'original-generation',
      status: 'signed-out',
    },
    {
      generation: 'original-generation',
      status: 'uncertain',
    },
  ] satisfies JournalRecord[])(
    'does not resurrect tokens after invalidation: $status',
    async (record) => {
      const { session, journal, api } = fixture();

      await session.login(credentials);

      journal.write(record);

      expect(session.getAccessToken()).toBeNull();

      journal.write({
        generation: 'original-generation',
        status: 'ready',
      });

      expect(session.getAccessToken()).toBeNull();

      await expect(session.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

      expect(api.refresh).not.toHaveBeenCalled();
    },
  );

  it('does not resurrect a token after the journal disappears', async () => {
    const { session, journal, clear } = fixture();

    await session.login(credentials);

    clear();

    expect(session.getSnapshot().status).toBe('uncertain');

    journal.write({
      generation: 'original-generation',
      status: 'ready',
    });

    expect(session.getAccessToken()).toBeNull();
  });

  it('does not resurrect a token after a storage failure', async () => {
    const { session, storage } = fixture();

    await session.login(credentials);

    storage.getItem.mockImplementationOnce(() => {
      throw new Error('storage unavailable');
    });

    expect(session.getAccessToken()).toBeNull();
    expect(session.getAccessToken()).toBeNull();
  });

  it('withholds access temporarily for a same-generation pending refresh', async () => {
    const { session, journal } = fixture();

    await session.login(credentials);

    journal.write({
      generation: 'original-generation',
      status: 'pending',
    });

    expect(session.getAccessToken()).toBeNull();

    journal.write({
      generation: 'original-generation',
      status: 'ready',
    });

    expect(session.getAccessToken()).toBe(response.accessToken);
  });

  it('allows explicit login after permanent local invalidation', async () => {
    const { session, journal } = fixture();

    await session.login(credentials);

    journal.write({
      generation: 'original-generation',
      status: 'uncertain',
    });

    expect(session.getAccessToken()).toBeNull();

    await session.login(credentials);

    expect(session.getAccessToken()).toBe(response.accessToken);
  });

  it('does not invalidate an operation that has not established a session', () => {
    const { api } = fixture();

    const manager = createSessionManager({
      api,
      lock: (operation) => operation(),
    });

    manager.invalidate('uncertain');

    expect(manager.getSnapshot().status).toBe('anonymous');
    expect(manager.getAccessToken()).toBeNull();
  });
});

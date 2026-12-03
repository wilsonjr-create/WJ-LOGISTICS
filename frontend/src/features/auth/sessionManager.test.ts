import { describe, expect, it, vi } from 'vitest';
import type { AuthApi } from './authApi';
import type { AuthenticationResponse } from './authContracts';
import { ApiError } from '../../shared/api/ApiError';
import {
  createSessionManager,
  SessionBusyError,
  SessionRecoveryRequiredError,
} from './sessionManager';
import type { SessionLock } from './sessionLock';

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
  password: 'synthetic-test-password',
};

const challenge = {
  headerName: 'X-XSRF-TOKEN',
  token: 'synthetic-csrf-token',
} as const;

function fixture(customLock?: SessionLock) {
  const api = {
    getCsrf: vi.fn<AuthApi['getCsrf']>().mockResolvedValue(challenge),
    login: vi.fn<AuthApi['login']>().mockResolvedValue(authentication),
    refresh: vi.fn<AuthApi['refresh']>().mockResolvedValue(authentication),
    logout: vi.fn<AuthApi['logout']>().mockResolvedValue(undefined),
  };

  let currentTime = 1000000;

  const lock: SessionLock = customLock ?? ((operation) => operation());

  const manager = createSessionManager({
    api,
    lock,
    now: () => currentTime,
  });

  return {
    api,
    manager,
    advance: (milliseconds: number) => {
      currentTime += milliseconds;
    },
  };
}

describe('secure session manager', () => {
  it('starts without authentication or access tokens', () => {
    const { manager, api } = fixture();

    expect(manager.getSnapshot()).toEqual({ status: 'anonymous' });
    expect(manager.getAccessToken()).toBeNull();
    expect(api.getCsrf).not.toHaveBeenCalled();
  });

  it('establishes an authenticated session in memory', async () => {
    const { manager, api } = fixture();

    const login = manager.login(credentials);

    expect(manager.getSnapshot()).toEqual({
      status: 'authenticating',
    });

    await login;

    expect(api.getCsrf).toHaveBeenCalledTimes(1);

    expect(api.login).toHaveBeenCalledWith(credentials, challenge.token);

    expect(manager.getAccessToken()).toBe(authentication.accessToken);

    expect(manager.getSnapshot()).toEqual({
      status: 'authenticated',
      user: {
        userId: authentication.userId,
        fullName: authentication.fullName,
        email: authentication.email,
        role: authentication.role,
      },
      expiresAt: 1900000,
    });

    expect(manager.getSnapshot()).not.toHaveProperty('accessToken');
    expect(manager.getSnapshot()).not.toHaveProperty('password');
    expect(manager.getSnapshot()).not.toHaveProperty('refreshToken');
  });

  it('does not expose an expired access token', async () => {
    const { manager, advance } = fixture();

    await manager.login(credentials);

    advance(899999);

    expect(manager.getAccessToken()).toBe(authentication.accessToken);

    advance(1);

    expect(manager.getAccessToken()).toBeNull();
  });

  it('restores a session through a fresh CSRF challenge', async () => {
    const { manager, api } = fixture();

    await manager.refresh();

    expect(api.getCsrf).toHaveBeenCalledTimes(1);
    expect(api.refresh).toHaveBeenCalledWith(challenge.token);
    expect(manager.getSnapshot().status).toBe('authenticated');
  });

  it('deduplicates simultaneous refresh calls within the same manager', async () => {
    const { manager, api } = fixture();

    const first = manager.refresh();
    const second = manager.refresh();
    const third = manager.refresh();

    expect(second).toBe(first);
    expect(third).toBe(first);

    expect(manager.getSnapshot().status).toBe('refreshing');
    expect(manager.getAccessToken()).toBeNull();

    await Promise.all([first, second, third]);

    expect(api.getCsrf).toHaveBeenCalledTimes(1);
    expect(api.refresh).toHaveBeenCalledTimes(1);
  });

  it('obtains a fresh challenge for each separate refresh', async () => {
    const { manager, api } = fixture();

    await manager.refresh();
    await manager.refresh();

    expect(api.getCsrf).toHaveBeenCalledTimes(2);
    expect(api.refresh).toHaveBeenCalledTimes(2);
  });

  it('replaces the previous access token after renewal', async () => {
    const { manager, api, advance } = fixture();

    await manager.login(credentials);

    advance(10000);

    api.refresh.mockResolvedValue({
      ...authentication,
      accessToken: 'synthetic-renewed-token',
    });

    const refreshing = manager.refresh();

    expect(manager.getAccessToken()).toBeNull();

    await refreshing;

    expect(manager.getAccessToken()).toBe('synthetic-renewed-token');

    expect(manager.getSnapshot()).toMatchObject({
      status: 'authenticated',
      expiresAt: 1910000,
    });
  });

  it('rejects conflicting authentication operations', async () => {
    const { manager, api } = fixture();

    let completeRefresh!: (response: AuthenticationResponse) => void;

    const pendingResponse = new Promise<AuthenticationResponse>((resolve) => {
      completeRefresh = resolve;
    });

    api.refresh.mockReturnValueOnce(pendingResponse);

    const refreshing = manager.refresh();

    try {
      await vi.waitFor(() => {
        expect(api.refresh).toHaveBeenCalledTimes(1);
      });

      expect(manager.getSnapshot().status).toBe('refreshing');
      expect(manager.getAccessToken()).toBeNull();

      await expect(manager.login(credentials)).rejects.toBeInstanceOf(SessionBusyError);

      await expect(manager.logout()).rejects.toBeInstanceOf(SessionBusyError);

      expect(api.login).not.toHaveBeenCalled();
      expect(api.logout).not.toHaveBeenCalled();
      expect(manager.getSnapshot().status).toBe('refreshing');
    } finally {
      completeRefresh(authentication);
      await refreshing;
    }

    expect(manager.getSnapshot().status).toBe('authenticated');
    expect(manager.getAccessToken()).toBe(authentication.accessToken);
    expect(api.refresh).toHaveBeenCalledTimes(1);
    expect(api.login).not.toHaveBeenCalled();
    expect(api.logout).not.toHaveBeenCalled();

    await expect(manager.logout()).resolves.toBeUndefined();

    expect(api.logout).toHaveBeenCalledTimes(1);
    expect(manager.getSnapshot().status).toBe('anonymous');
    expect(manager.getAccessToken()).toBeNull();
  });

  it('rejects concurrent login requests', async () => {
    const { manager, api } = fixture();

    const first = manager.login(credentials);

    await expect(manager.login(credentials)).rejects.toBeInstanceOf(SessionBusyError);

    await first;

    expect(api.login).toHaveBeenCalledTimes(1);
  });

  it('clears the access token when logout begins', async () => {
    const { manager, api } = fixture();

    await manager.login(credentials);

    const logout = manager.logout();

    expect(manager.getSnapshot().status).toBe('signing-out');
    expect(manager.getAccessToken()).toBeNull();

    await logout;

    expect(api.logout).toHaveBeenCalledWith(challenge.token);
    expect(manager.getSnapshot()).toEqual({ status: 'anonymous' });
    expect(manager.getAccessToken()).toBeNull();
  });

  it('allows logout when no in-memory access token exists', async () => {
    const { manager, api } = fixture();

    await manager.logout();

    expect(api.logout).toHaveBeenCalledTimes(1);
    expect(manager.getSnapshot().status).toBe('anonymous');
  });

  it.each(['network', 'timeout', 'unauthorized'] as const)(
    'does not automatically repeat failed refresh: %s',
    async (kind) => {
      const { manager, api } = fixture();

      await manager.login(credentials);

      api.refresh.mockRejectedValue(new ApiError(kind));

      await expect(manager.refresh()).rejects.toMatchObject({ kind });

      expect(manager.getAccessToken()).toBeNull();
      expect(manager.getSnapshot().status).toBe('uncertain');

      await expect(manager.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);

      expect(api.refresh).toHaveBeenCalledTimes(1);
    },
  );

  it('fails closed if the CSRF challenge cannot be obtained', async () => {
    const { manager, api } = fixture();

    api.getCsrf.mockRejectedValue(new ApiError('network'));

    await expect(manager.login(credentials)).rejects.toMatchObject({
      kind: 'network',
    });

    expect(api.login).not.toHaveBeenCalled();
    expect(manager.getAccessToken()).toBeNull();
    expect(manager.getSnapshot().status).toBe('uncertain');
  });

  it('allows explicit login to recover an uncertain session', async () => {
    const { manager, api } = fixture();

    api.refresh.mockRejectedValueOnce(new ApiError('timeout'));

    await expect(manager.refresh()).rejects.toThrow();

    await manager.login(credentials);

    expect(manager.getSnapshot().status).toBe('authenticated');

    await expect(manager.refresh()).resolves.toBeUndefined();
  });

  it('does not claim a failed logout was successful', async () => {
    const { manager, api } = fixture();

    await manager.login(credentials);

    api.logout.mockRejectedValueOnce(new ApiError('network'));

    await expect(manager.logout()).rejects.toMatchObject({
      kind: 'network',
    });

    expect(manager.getAccessToken()).toBeNull();
    expect(manager.getSnapshot().status).toBe('uncertain');

    await expect(manager.refresh()).rejects.toBeInstanceOf(SessionRecoveryRequiredError);
  });

  it('allows explicit logout to resolve an uncertain state', async () => {
    const { manager, api } = fixture();

    api.refresh.mockRejectedValueOnce(new ApiError('timeout'));

    await expect(manager.refresh()).rejects.toThrow();

    await manager.logout();

    expect(manager.getSnapshot()).toEqual({ status: 'anonymous' });
  });

  it('does not call the backend when secure coordination fails', async () => {
    const failingLock: SessionLock = async () => {
      throw new Error('Lock unavailable');
    };

    const { manager, api } = fixture(failingLock);

    await expect(manager.login(credentials)).rejects.toThrow('Lock unavailable');

    expect(api.getCsrf).not.toHaveBeenCalled();
    expect(api.login).not.toHaveBeenCalled();
    expect(manager.getSnapshot().status).toBe('uncertain');
  });

  it('keeps independently created managers isolated in memory', async () => {
    const first = fixture();
    const second = fixture();

    await first.manager.login(credentials);

    expect(first.manager.getAccessToken()).toBe(authentication.accessToken);
    expect(second.manager.getAccessToken()).toBeNull();
    expect(second.manager.getSnapshot().status).toBe('anonymous');
  });

  it('does not persist credentials or tokens in browser storage', async () => {
    const { manager } = fixture();

    const localWrite = vi.spyOn(Storage.prototype, 'setItem');

    try {
      await manager.login(credentials);
      await manager.refresh();
      await manager.logout();

      expect(localWrite).not.toHaveBeenCalled();
    } finally {
      localWrite.mockRestore();
    }
  });
});

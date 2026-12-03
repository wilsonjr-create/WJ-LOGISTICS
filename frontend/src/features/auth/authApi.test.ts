import { describe, expect, it, vi } from 'vitest';
import type { HttpClient } from '../../shared/api/httpClient';
import { ApiError } from '../../shared/api/ApiError';
import { createAuthApi } from './authApi';
import { userRoles } from './authContracts';

const authentication = {
  accessToken: 'synthetic-access-token',
  tokenType: 'Bearer',
  expiresIn: 900,
  userId: '00000000-0000-4000-8000-000000000001',
  fullName: 'Test Operator',
  email: 'operator@example.test',
  role: userRoles[0],
};

function fixture() {
  const request = vi.fn<HttpClient['request']>();
  const api = createAuthApi({ request });

  return { request, api };
}

describe('authentication API adapter', () => {
  it('obtains a CSRF challenge', async () => {
    const { request, api } = fixture();

    const challenge = {
      headerName: 'X-XSRF-TOKEN',
      token: 'synthetic-csrf-token',
    };

    request.mockResolvedValue(challenge);

    await expect(api.getCsrf()).resolves.toEqual(challenge);

    expect(request).toHaveBeenCalledWith('/api/v1/auth/csrf');
  });

  it('submits login credentials with CSRF protection', async () => {
    const { request, api } = fixture();

    request.mockResolvedValue(authentication);

    const credentials = {
      email: 'operator@example.test',
      password: 'synthetic-test-password',
    };

    await expect(api.login(credentials, 'synthetic-csrf-token')).resolves.toEqual(authentication);

    expect(request).toHaveBeenCalledWith('/api/v1/auth/login', {
      method: 'POST',
      body: credentials,
      csrfToken: 'synthetic-csrf-token',
    });
  });

  it('refreshes using the cookie-based backend contract', async () => {
    const { request, api } = fixture();

    request.mockResolvedValue(authentication);

    await expect(api.refresh('synthetic-csrf-token')).resolves.toEqual(authentication);

    expect(request).toHaveBeenCalledTimes(1);

    expect(request).toHaveBeenCalledWith('/api/v1/auth/refresh', {
      method: 'POST',
      csrfToken: 'synthetic-csrf-token',
    });
  });

  it('logs out using the cookie-based backend contract', async () => {
    const { request, api } = fixture();

    request.mockResolvedValue(undefined);

    await expect(api.logout('synthetic-csrf-token')).resolves.toBeUndefined();

    expect(request).toHaveBeenCalledWith('/api/v1/auth/logout', {
      method: 'POST',
      csrfToken: 'synthetic-csrf-token',
    });
  });

  it('rejects an unexpected logout response body', async () => {
    const { request, api } = fixture();

    request.mockResolvedValue({ unexpected: true });

    await expect(api.logout('synthetic-csrf-token')).rejects.toMatchObject({
      kind: 'protocol',
    });
  });

  it('does not retry a rejected refresh operation', async () => {
    const { request, api } = fixture();

    request.mockRejectedValue(new ApiError('unauthorized', 401));

    await expect(api.refresh('synthetic-csrf-token')).rejects.toMatchObject({
      kind: 'unauthorized',
    });

    expect(request).toHaveBeenCalledTimes(1);
  });

  it('rejects malformed authentication responses', async () => {
    const { request, api } = fixture();

    request.mockResolvedValue({ accessToken: 'incomplete-response' });

    await expect(api.refresh('synthetic-csrf-token')).rejects.toMatchObject({
      kind: 'protocol',
    });
  });
});

import type { HttpClient } from '../../shared/api/httpClient';
import { parseAuthenticationResponse, parseCsrfChallenge } from './authContracts';
import type { AuthenticationResponse, CsrfChallenge, LoginCredentials } from './authContracts';
import { ApiError } from '../../shared/api/ApiError';

export function createAuthApi(client: HttpClient) {
  async function getCsrf(): Promise<CsrfChallenge> {
    return parseCsrfChallenge(await client.request('/api/v1/auth/csrf'));
  }

  async function login(
    credentials: LoginCredentials,
    csrfToken: string,
  ): Promise<AuthenticationResponse> {
    return parseAuthenticationResponse(
      await client.request('/api/v1/auth/login', {
        method: 'POST',
        body: {
          email: credentials.email,
          password: credentials.password,
        },
        csrfToken,
      }),
    );
  }

  async function refresh(csrfToken: string): Promise<AuthenticationResponse> {
    return parseAuthenticationResponse(
      await client.request('/api/v1/auth/refresh', {
        method: 'POST',
        csrfToken,
      }),
    );
  }

  async function logout(csrfToken: string): Promise<void> {
    const result = await client.request('/api/v1/auth/logout', {
      method: 'POST',
      csrfToken,
    });

    if (result !== undefined) {
      throw new ApiError('protocol');
    }
  }

  return {
    getCsrf,
    login,
    refresh,
    logout,
  };
}

export type AuthApi = ReturnType<typeof createAuthApi>;

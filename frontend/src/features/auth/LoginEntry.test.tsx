import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { SessionLockProvider } from './sessionLock';

const journalKey = 'wj-logistics-session-journal-v1';
const originalLocks = Object.getOwnPropertyDescriptor(navigator, 'locks');

beforeEach(() => {
  vi.resetModules();
  localStorage.clear();
  sessionStorage.clear();
});

afterEach(() => {
  cleanup();
  if (originalLocks) Object.defineProperty(navigator, 'locks', originalLocks);
  else Reflect.deleteProperty(navigator, 'locks');
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
  localStorage.clear();
  sessionStorage.clear();
});

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

async function fixture({ baseUrl = 'https://gateway.example.test', loginFails = false } = {}) {
  const requests: { url: URL; init: RequestInit }[] = [];
  const lockNames: string[] = [];
  const locks: SessionLockProvider = {
    request<T>(name: string, _options: { mode: 'exclusive' }, operation: () => Promise<T>) {
      lockNames.push(name);
      return operation();
    },
  };
  Object.defineProperty(navigator, 'locks', { configurable: true, value: locks });
  vi.stubGlobal('isSecureContext', true);
  vi.stubEnv('VITE_API_BASE_URL', baseUrl);

  const fetch = vi.fn<typeof globalThis.fetch>().mockImplementation(async (input, init) => {
    if (!init) throw new Error('Expected explicit request options');
    const url = new URL(String(input));
    requests.push({ url, init });
    switch (url.pathname) {
      case '/api/v1/auth/csrf':
        return jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'browser-csrf-token' });
      case '/api/v1/auth/login':
        return loginFails
          ? jsonResponse({ message: 'Unauthorized' }, 401)
          : jsonResponse({
              accessToken: 'browser-access-token',
              tokenType: 'Bearer',
              expiresIn: 900,
              userId: '00000000-0000-4000-8000-000000000001',
              fullName: 'Browser Operator',
              email: 'operator@example.test',
              role: 'ADMIN',
            });
      case '/api/v1/dispatches':
        return jsonResponse([]);
      case '/api/v1/vehicles':
        return jsonResponse([
          {
            id: 'vehicle-browser-1',
            licensePlate: '1234 ABC',
            manufacturer: 'Volvo',
            model: 'FH16',
            mileage: 120000,
            status: 'AVAILABLE',
          },
        ]);
      case '/api/v1/auth/logout':
        return new Response(null, { status: 204 });
      default:
        throw new Error(`Unexpected request: ${url.pathname}`);
    }
  });
  vi.stubGlobal('fetch', fetch);

  const { LoginEntry } = await import('./LoginEntry');
  render(<LoginEntry />);

  function signIn() {
    fireEvent.change(screen.getByLabelText('Email address'), {
      target: { value: 'operator@example.test' },
    });
    fireEvent.change(screen.getByLabelText('Password', { exact: true }), {
      target: { value: 'browser-password' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Sign in to workspace' }));
  }

  return { signIn, requests, fetch, lockNames };
}

describe('browser workspace integration', () => {
  it('connects login, authenticated fleet access and logout through the browser adapters', async () => {
    const { signIn, requests, lockNames } = await fixture();
    signIn();

    expect(await screen.findByRole('rowheader', { name: '1234 ABC' })).toBeInTheDocument();
    expect(screen.getByText('Browser Operator')).toBeInTheDocument();

    const login = requests.find(({ url }) => url.pathname === '/api/v1/auth/login');
    expect(login?.init.method).toBe('POST');
    expect(new Headers(login?.init.headers).get('X-XSRF-TOKEN')).toBe('browser-csrf-token');
    expect(JSON.parse(String(login?.init.body))).toEqual({
      email: 'operator@example.test',
      password: 'browser-password',
    });
    const fleet = requests.find(({ url }) => url.pathname === '/api/v1/vehicles');
    expect(new Headers(fleet?.init.headers).get('Authorization')).toBe(
      'Bearer browser-access-token',
    );

    const reservations = requests.find(({ url }) => url.pathname === '/api/v1/dispatches');
    expect(reservations?.init.method).toBe('GET');
    expect(new Headers(reservations?.init.headers).get('Authorization')).toBe(
      'Bearer browser-access-token',
    );

    const stored = Object.keys(localStorage)
      .map((key) => localStorage.getItem(key))
      .join(' ');
    for (const secret of ['browser-access-token', 'browser-password', 'browser-csrf-token']) {
      expect(document.body.textContent).not.toContain(secret);
      expect(stored).not.toContain(secret);
      expect(JSON.stringify(sessionStorage)).not.toContain(secret);
    }

    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));
    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Sign in to workspace' })).toBeEnabled();
    });
    expect(screen.queryByRole('rowheader', { name: '1234 ABC' })).not.toBeInTheDocument();
    const logout = requests.find(({ url }) => url.pathname === '/api/v1/auth/logout');
    expect(logout?.init.method).toBe('POST');
    expect(new Headers(logout?.init.headers).get('X-XSRF-TOKEN')).toBe('browser-csrf-token');
    expect(JSON.parse(localStorage.getItem(journalKey) ?? '{}')).toMatchObject({
      status: 'signed-out',
    });
    expect(lockNames).toEqual(['wj-logistics-auth-session-v1', 'wj-logistics-auth-session-v1']);
    for (const { url, init } of requests) {
      expect(url.origin).toBe('https://gateway.example.test');
      expect(init.credentials).toBe('include');
    }
  });

  it('uses the default HTTPS gateway and exposes a safe error for rejected credentials', async () => {
    const { signIn, requests } = await fixture({ baseUrl: '', loginFails: true });
    signIn();
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password.');
    expect(screen.getByLabelText('Password', { exact: true })).toHaveValue('');
    expect(requests.map(({ url }) => url.pathname)).toEqual([
      '/api/v1/auth/csrf',
      '/api/v1/auth/login',
    ]);
    expect(requests.every(({ url }) => url.origin === 'https://localhost:8080')).toBe(true);
    expect(
      screen.queryByRole('heading', { name: 'Operations Control Center' }),
    ).not.toBeInTheDocument();
  });

  it('removes fleet records when another tab ends the coordinated browser session', async () => {
    const { signIn, fetch } = await fixture();
    signIn();
    await screen.findByRole('rowheader', { name: '1234 ABC' });
    const callsBeforeInvalidation = fetch.mock.calls.length;

    await act(async () => {
      localStorage.setItem(
        journalKey,
        JSON.stringify({ generation: 'another-tab', status: 'signed-out' }),
      );
      window.dispatchEvent(new StorageEvent('storage', { key: journalKey }));
    });

    expect(screen.getByRole('button', { name: 'Sign in to workspace' })).toBeEnabled();
    expect(screen.queryByRole('rowheader', { name: '1234 ABC' })).not.toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(callsBeforeInvalidation);
  });
});

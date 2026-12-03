import { describe, expect, it, vi } from 'vitest';
import { createHttpClient } from './httpClient';

const baseUrl = 'https://localhost:8080';

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
    },
  });
}

describe('secure HTTP client', () => {
  it.each([
    'http://localhost:8080',
    'https://user:password@example.test',
    'https://example.test/private',
    'https://example.test/?query=value',
    'https://example.test/#fragment',
  ])('rejects unsafe API origin %s', (origin) => {
    expect(() => createHttpClient({ baseUrl: origin })).toThrow();
  });

  it.each([0, -1, Number.NaN, Number.POSITIVE_INFINITY])(
    'rejects invalid timeout %s',
    (timeoutMs) => {
      expect(() => createHttpClient({ baseUrl, timeoutMs })).toThrow();
    },
  );

  it.each([
    'https://external.test/api/v1/auth/login',
    '//external.test/api/v1/auth/login',
    '/internal/fallback',
    '/api/v1/../../internal',
    '/api/v1/auth/login#fragment',
  ])('rejects unsafe request path %s', async (path) => {
    const fetchImpl = vi.fn<typeof fetch>();
    const client = createHttpClient({ baseUrl, fetchImpl });

    await expect(client.request(path)).rejects.toMatchObject({
      kind: 'protocol',
    });

    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it('rejects a GET request body', async () => {
    const fetchImpl = vi.fn<typeof fetch>();
    const client = createHttpClient({ baseUrl, fetchImpl });

    await expect(client.request('/api/v1/vehicles', { body: {} })).rejects.toMatchObject({
      kind: 'protocol',
    });

    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it('uses secure fetch defaults', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(json({ ok: true }));
    const client = createHttpClient({ baseUrl, fetchImpl });

    await expect(client.request('/api/v1/auth/csrf')).resolves.toEqual({
      ok: true,
    });

    expect(fetchImpl).toHaveBeenCalledTimes(1);

    expect(fetchImpl).toHaveBeenCalledWith(
      `${baseUrl}/api/v1/auth/csrf`,
      expect.objectContaining({
        method: 'GET',
        credentials: 'include',
        cache: 'no-store',
        redirect: 'error',
      }),
    );
  });

  it('transmits explicitly supplied authentication headers', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(json({ ok: true }));
    const client = createHttpClient({ baseUrl, fetchImpl });

    await client.request('/api/v1/auth/login', {
      method: 'POST',
      body: { email: 'operator@example.test' },
      accessToken: 'test-access-token',
      csrfToken: 'test-csrf-token',
    });

    const init = fetchImpl.mock.calls[0]?.[1];
    const headers = new Headers(init?.headers);

    expect(headers.get('Authorization')).toBe('Bearer test-access-token');
    expect(headers.get('X-XSRF-TOKEN')).toBe('test-csrf-token');
    expect(headers.get('Content-Type')).toBe('application/json');
    expect(init?.body).toBe('{"email":"operator@example.test"}');
  });

  it('does not attach credentials as authorization by default', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(json({}));
    const client = createHttpClient({ baseUrl, fetchImpl });

    await client.request('/api/v1/auth/csrf');

    const headers = new Headers(fetchImpl.mock.calls[0]?.[1]?.headers);

    expect(headers.has('Authorization')).toBe(false);
    expect(headers.has('X-XSRF-TOKEN')).toBe(false);
    expect(headers.has('Content-Type')).toBe(false);
  });

  it('handles an empty successful response', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 204 }));

    const client = createHttpClient({ baseUrl, fetchImpl });

    await expect(
      client.request('/api/v1/auth/logout', { method: 'POST' }),
    ).resolves.toBeUndefined();
  });

  it.each([400, 401, 403, 429, 503])(
    'normalizes HTTP errors without retrying: %s',
    async (status) => {
      const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(
        new Response('sensitive upstream details', {
          status,
          headers: {
            'X-Correlation-ID': 'test-correlation',
          },
        }),
      );

      const client = createHttpClient({ baseUrl, fetchImpl });

      await expect(client.request('/api/v1/auth/login')).rejects.toMatchObject({
        status,
        correlationId: 'test-correlation',
      });

      expect(fetchImpl).toHaveBeenCalledTimes(1);
    },
  );

  it('rejects unexpected successful media types', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(new Response('<html></html>'));

    const client = createHttpClient({ baseUrl, fetchImpl });

    await expect(client.request('/api/v1/auth/csrf')).rejects.toMatchObject({
      kind: 'protocol',
    });
  });

  it('rejects malformed JSON', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(
      new Response('{invalid', {
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    const client = createHttpClient({ baseUrl, fetchImpl });

    await expect(client.request('/api/v1/auth/csrf')).rejects.toMatchObject({
      kind: 'protocol',
    });
  });

  it('normalizes network failures without exposing upstream errors', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockRejectedValue(new Error('private network details'));

    const client = createHttpClient({ baseUrl, fetchImpl });

    await expect(client.request('/api/v1/auth/csrf')).rejects.toMatchObject({
      kind: 'network',
      message: 'API request failed: network',
    });

    expect(fetchImpl).toHaveBeenCalledTimes(1);
  });

  it('aborts a timed-out request without retrying', async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockImplementation(
      (_input, init) =>
        new Promise<Response>((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => reject(new Error('aborted')), {
            once: true,
          });
        }),
    );

    const client = createHttpClient({
      baseUrl,
      fetchImpl,
      timeoutMs: 20,
    });

    await expect(client.request('/api/v1/auth/refresh')).rejects.toMatchObject({
      kind: 'timeout',
    });

    expect(fetchImpl).toHaveBeenCalledTimes(1);
  });
});

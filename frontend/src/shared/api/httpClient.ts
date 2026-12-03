import { ApiError, classifyStatus } from './ApiError';

export interface HttpClientOptions {
  baseUrl: string;
  fetchImpl?: typeof fetch;
  timeoutMs?: number;
}

export interface HttpRequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  accessToken?: string;
  csrfToken?: string;
}

export function createHttpClient({
  baseUrl,
  fetchImpl = globalThis.fetch,
  timeoutMs = 10000,
}: HttpClientOptions) {
  const base = new URL(baseUrl);

  if (
    base.protocol !== 'https:' ||
    base.username !== '' ||
    base.password !== '' ||
    base.pathname !== '/' ||
    base.search !== '' ||
    base.hash !== ''
  ) {
    throw new ApiError('protocol');
  }

  if (!Number.isFinite(timeoutMs) || timeoutMs <= 0) {
    throw new ApiError('protocol');
  }

  async function request(path: string, options: HttpRequestOptions = {}): Promise<unknown> {
    if (!path.startsWith('/api/v1/')) {
      throw new ApiError('protocol');
    }

    const url = new URL(path, base.origin);

    if (url.origin !== base.origin || !url.pathname.startsWith('/api/v1/') || url.hash !== '') {
      throw new ApiError('protocol');
    }

    const method = options.method ?? 'GET';

    if (method === 'GET' && options.body !== undefined) {
      throw new ApiError('protocol');
    }

    const headers = new Headers({
      Accept: 'application/json',
    });

    if (options.body !== undefined) {
      headers.set('Content-Type', 'application/json');
    }

    if (options.accessToken !== undefined) {
      headers.set('Authorization', `Bearer ${options.accessToken}`);
    }

    if (options.csrfToken !== undefined) {
      headers.set('X-XSRF-TOKEN', options.csrfToken);
    }

    const controller = new AbortController();

    const timer = setTimeout(() => controller.abort(), timeoutMs);

    try {
      const init: RequestInit = {
        method,
        headers,
        credentials: 'include',
        cache: 'no-store',
        redirect: 'error',
        signal: controller.signal,
      };

      if (options.body !== undefined) {
        init.body = JSON.stringify(options.body);
      }

      const response = await fetchImpl(url.toString(), init);

      if (!response.ok) {
        const correlationId = response.headers.get('X-Correlation-ID');

        throw new ApiError(classifyStatus(response.status), response.status, correlationId);
      }

      if (response.status === 204) {
        return undefined;
      }

      const mediaType = response.headers.get('Content-Type')?.split(';')[0]?.trim().toLowerCase();

      if (mediaType !== 'application/json') {
        throw new ApiError('protocol', response.status);
      }

      try {
        return (await response.json()) as unknown;
      } catch {
        if (controller.signal.aborted) {
          throw new ApiError('timeout');
        }

        throw new ApiError('protocol', response.status);
      }
    } catch (error) {
      if (error instanceof ApiError) {
        throw error;
      }

      if (controller.signal.aborted) {
        throw new ApiError('timeout');
      }

      throw new ApiError('network');
    } finally {
      clearTimeout(timer);
    }
  }

  return { request };
}

export type HttpClient = ReturnType<typeof createHttpClient>;

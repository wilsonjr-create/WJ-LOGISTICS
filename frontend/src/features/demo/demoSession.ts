export interface DemoSession {
  workspaceId: string;
  expiresAt: string;
}

const sessionPath = '/api/demo/v1/session';
const workspacePattern = /^[a-f\d]{8}(?:-[a-f\d]{4}){3}-[a-f\d]{12}$/;

export async function requestDemoSession(
  method: 'GET' | 'POST' | 'DELETE',
  signal = AbortSignal.timeout(10000),
): Promise<DemoSession | null> {
  const response = await fetchDemo(sessionPath, method, signal);

  if (method === 'POST' && response.status === 409) {
    return requestDemoSession('GET', signal);
  }

  if (response.status === 401 && method !== 'POST') return null;
  if (method === 'DELETE' && response.status === 204) return null;

  if (
    method === 'DELETE' ||
    response.status !== (method === 'POST' ? 201 : 200) ||
    response.headers.get('Content-Type')?.split(';')[0]?.trim() !== 'application/json'
  ) {
    throw new Error('Demo session request failed');
  }

  const body = (await response.json()) as Partial<DemoSession> | null;
  if (
    typeof body?.workspaceId !== 'string' ||
    !workspacePattern.test(body.workspaceId) ||
    typeof body.expiresAt !== 'string' ||
    !Number.isFinite(Date.parse(body.expiresAt))
  ) {
    throw new Error('Invalid demo session response');
  }

  return { workspaceId: body.workspaceId, expiresAt: body.expiresAt };
}

export function fetchDemo(
  path:
    | '/api/demo/v1/session'
    | '/api/demo/v1/workspace'
    | `/api/demo/v1/workspace/deliveries/${string}`,
  method: 'GET' | 'POST' | 'DELETE',
  signal: AbortSignal,
): Promise<Response> {
  return fetch(path, {
    method,
    signal,
    mode: 'same-origin',
    credentials: 'same-origin',
    cache: 'no-store',
    redirect: 'error',
    headers: method === 'GET' ? { Accept: 'application/json' } : { 'X-WJ-Demo-Request': '1' },
  });
}

import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { DemoSessionPanel } from './DemoSessionPanel';
import { requestDemoSession } from './demoSession';

const session = {
  workspaceId: '00000000-0000-4000-8000-000000000001',
  expiresAt: '2027-01-01T00:30:00Z',
};

function json(status: number, body: unknown = session) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

afterEach(() => vi.unstubAllGlobals());

describe('Live Demo session', () => {
  it('opens and closes a session using the same-origin cookie boundary', async () => {
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(json(201))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', fetch);

    render(<DemoSessionPanel language="pt" />);
    fireEvent.click(await screen.findByRole('button', { name: 'Iniciar demonstração' }));
    expect(await screen.findByText('Sessão da demo ativa')).toBeVisible();
    expect(screen.getByText('Expira às')).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'Encerrar sessão da demo' }));
    expect(await screen.findByText('Sessão da demo encerrada')).toBeVisible();

    expect(fetch.mock.calls.map(([path]) => path)).toEqual(Array(3).fill('/api/demo/v1/session'));
    expect(fetch.mock.calls.map(([, init]) => init.method)).toEqual(['GET', 'POST', 'DELETE']);
    expect(fetch).toHaveBeenNthCalledWith(
      2,
      '/api/demo/v1/session',
      expect.objectContaining({
        mode: 'same-origin',
        credentials: 'same-origin',
        headers: { 'X-WJ-Demo-Request': '1' },
        redirect: 'error',
      }),
    );
  });

  it('restores an active session and allows logout to be retried after an outage', async () => {
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(new Response(null, { status: 503 }))
      .mockResolvedValueOnce(new Response(null, { status: 401 }));
    vi.stubGlobal('fetch', fetch);

    render(<DemoSessionPanel language="en" />);
    fireEvent.click(await screen.findByRole('button', { name: 'End demo session' }));
    expect(await screen.findByRole('alert')).toBeVisible();
    expect(screen.getByText('Demo session active')).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'End demo session' }));
    expect(await screen.findByText('Demo session ended')).toBeVisible();
  });

  it('allows a failed initial check to be retried before admission', async () => {
    const fetch = vi.fn().mockRejectedValueOnce(new Error('offline'));
    fetch.mockResolvedValueOnce(new Response(null, { status: 401 }));
    vi.stubGlobal('fetch', fetch);

    render(<DemoSessionPanel language="en" />);
    expect(await screen.findByRole('alert')).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'Check session' }));
    expect(await screen.findByRole('button', { name: 'Start demo' })).toBeEnabled();
    expect(fetch.mock.calls.map(([, init]) => init.method)).toEqual(['GET', 'GET']);
  });

  it('reconciles an existing session after an admission conflict', async () => {
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 409 }))
      .mockResolvedValueOnce(json(200));
    vi.stubGlobal('fetch', fetch);

    await expect(requestDemoSession('POST')).resolves.toEqual(session);
    expect(fetch.mock.calls.map(([, init]) => init.method)).toEqual(['POST', 'GET']);
  });

  it.each([null, {}, { ...session, expiresAt: 'invalid' }])(
    'rejects invalid session metadata (%j)',
    async (body) => {
      vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(json(200, body)));
      await expect(requestDemoSession('GET')).rejects.toThrow('Invalid demo session response');
    },
  );
});

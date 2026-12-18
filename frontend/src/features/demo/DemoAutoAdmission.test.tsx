import { StrictMode } from 'react';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { DemoSessionPanel } from './DemoSessionPanel';

vi.mock('./DemoDeliveryMap', () => ({
  DemoSpainMap: () => <p>Manual entry map</p>,
}));

vi.mock('./DemoWorkspacePanel', () => ({
  DemoWorkspacePanel: ({
    workspaceId,
    onSessionLost,
  }: {
    workspaceId: string;
    onSessionLost: () => void;
  }) => (
    <div data-enterprise-workspace>
      <p>Workspace {workspaceId}</p>
      <button onClick={onSessionLost}>Simulate expired workspace</button>
    </div>
  ),
}));

const session = {
  workspaceId: '00000000-0000-4000-8000-000000000001',
  expiresAt: '2027-01-01T00:30:00Z',
};

function success(status: 200 | 201) {
  return new Response(JSON.stringify(session), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function methods(fetcher: ReturnType<typeof vi.fn>) {
  return fetcher.mock.calls.map(([, options]) => (options as RequestInit).method);
}

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe('direct dashboard admission', () => {
  it('opens the dashboard without a second click and preserves the session cookie boundary', async () => {
    let resolveAdmission!: (value: Response) => void;
    const admission = new Promise<Response>((resolve) => {
      resolveAdmission = resolve;
    });
    const fetcher = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockReturnValueOnce(admission);
    vi.stubGlobal('fetch', fetcher);
    render(<DemoSessionPanel language="en" autoStart />);

    await waitFor(() => expect(methods(fetcher)).toEqual(['GET', 'POST']));
    expect(screen.getByRole('status')).toHaveTextContent('Opening your operations dashboard');
    expect(screen.queryByRole('button', { name: 'Start demo' })).not.toBeInTheDocument();
    expect(screen.queryByText('Manual entry map')).not.toBeInTheDocument();
    expect(fetcher).toHaveBeenNthCalledWith(
      2,
      '/api/demo/v1/session',
      expect.objectContaining({
        method: 'POST',
        credentials: 'same-origin',
        mode: 'same-origin',
        headers: { 'X-WJ-Demo-Request': '1' },
        redirect: 'error',
      }),
    );
    await act(async () => resolveAdmission(success(201)));
    expect(await screen.findByText('Workspace ' + session.workspaceId)).toBeVisible();
    expect(screen.getByRole('button', { name: 'End demo session' })).toBeEnabled();
  });

  it('issues only one admission even when StrictMode repeats the initial effect', async () => {
    const fetcher = vi.fn((_path: string, options: RequestInit) =>
      Promise.resolve(
        options.method === 'GET' ? new Response(null, { status: 401 }) : success(201),
      ),
    );
    vi.stubGlobal('fetch', fetcher);
    render(
      <StrictMode>
        <DemoSessionPanel language="en" autoStart />
      </StrictMode>,
    );
    expect(await screen.findByText('Workspace ' + session.workspaceId)).toBeVisible();
    expect(methods(fetcher).filter((method) => method === 'POST')).toHaveLength(1);
  });

  it('restores an existing session without unnecessary admission', async () => {
    const fetcher = vi.fn().mockResolvedValueOnce(success(200));
    vi.stubGlobal('fetch', fetcher);
    render(<DemoSessionPanel language="pt" autoStart />);
    expect(await screen.findByText('Workspace ' + session.workspaceId)).toBeVisible();
    expect(screen.getByRole('button', { name: 'Encerrar sessão da demo' })).toBeEnabled();
    expect(methods(fetcher)).toEqual(['GET']);
  });

  it('fails closed after an unavailable session check, then retries without a loop', async () => {
    const fetcher = vi
      .fn()
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(success(201));
    vi.stubGlobal('fetch', fetcher);
    render(<DemoSessionPanel language="pt" autoStart />);
    expect(await screen.findByRole('alert')).toBeVisible();
    expect(methods(fetcher)).toEqual(['GET']);
    fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(await screen.findByText('Workspace ' + session.workspaceId)).toBeVisible();
    expect(methods(fetcher)).toEqual(['GET', 'GET', 'POST']);
  });

  it('checks for an admitted session before retrying a failed creation', async () => {
    const fetcher = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(new Response(null, { status: 503 }))
      .mockResolvedValueOnce(success(200));
    vi.stubGlobal('fetch', fetcher);
    render(<DemoSessionPanel language="en" autoStart />);
    expect(await screen.findByRole('alert')).toBeVisible();
    expect(methods(fetcher)).toEqual(['GET', 'POST']);
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('Workspace ' + session.workspaceId)).toBeVisible();
    expect(methods(fetcher)).toEqual(['GET', 'POST', 'GET']);
  });

  it('does not create another session after explicit logout or server expiration', async () => {
    const fetcher = vi
      .fn()
      .mockResolvedValueOnce(success(200))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(success(201));
    vi.stubGlobal('fetch', fetcher);
    render(<DemoSessionPanel language="en" autoStart />);
    fireEvent.click(await screen.findByRole('button', { name: 'End demo session' }));
    expect(await screen.findByText('Demo session ended')).toBeVisible();
    expect(methods(fetcher)).toEqual(['GET', 'DELETE']);

    fireEvent.click(screen.getByRole('button', { name: 'Start demo' }));
    expect(await screen.findByText('Workspace ' + session.workspaceId)).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'Simulate expired workspace' }));
    expect(screen.getByRole('button', { name: 'Start demo' })).toBeEnabled();
    expect(screen.queryByText('Workspace ' + session.workspaceId)).not.toBeInTheDocument();
    expect(methods(fetcher)).toEqual(['GET', 'DELETE', 'GET', 'POST']);
  });
});

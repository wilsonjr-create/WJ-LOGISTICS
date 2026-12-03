import { renderToString } from 'react-dom/server';
import { act, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { AuthApi } from './authApi';
import { createCoordinatedSession } from './coordinatedSession';
import { createReactiveSession } from './reactiveSession';
import { createSessionJournal } from './sessionJournal';
import { useSession } from './useSession';

function fixture() {
  let raw: string | null = null;

  const api = {
    getCsrf: vi.fn<AuthApi['getCsrf']>().mockResolvedValue({
      headerName: 'X-XSRF-TOKEN',
      token: 'synthetic-csrf',
    }),
    login: vi.fn<AuthApi['login']>().mockResolvedValue({
      accessToken: 'synthetic-access-token',
      tokenType: 'Bearer',
      expiresIn: 900,
      userId: '00000000-0000-4000-8000-000000000001',
      fullName: 'Test Operator',
      email: 'operator@example.test',
      role: 'ADMIN',
    }),
    refresh: vi.fn<AuthApi['refresh']>(),
    logout: vi.fn<AuthApi['logout']>().mockResolvedValue(undefined),
  };

  const journal = createSessionJournal({
    getItem: () => raw,
    setItem: (_key, value) => {
      raw = value;
    },
  });

  const session = createCoordinatedSession({
    api,
    journal,
    lock: (operation) => operation(),
    newGeneration: () => 'test-generation',
  });

  let notify: () => void = () => {};

  const unsubscribe = vi.fn();

  const store = createReactiveSession({
    session,
    signals: {
      subscribe(listener) {
        notify = listener;
        return unsubscribe;
      },
    },
  });

  function Probe() {
    const snapshot = useSession(store);

    return (
      <section>
        <p role="status">{snapshot.status}</p>
        {snapshot.status === 'authenticated' && <p>{snapshot.user.fullName}</p>}
      </section>
    );
  }

  return {
    Probe,
    store,
    journal,
    unsubscribe,
    notify: () => notify(),
  };
}

describe('React session subscription', () => {
  it('uses an anonymous server snapshot without exposing authenticated identity', async () => {
    const { Probe, store } = fixture();

    await store.login({
      email: 'operator@example.test',
      password: 'synthetic-password',
    });

    expect(store.getSnapshot().status).toBe('authenticated');
    expect(store.getAccessToken()).toBe('synthetic-access-token');

    const subscribe = vi.spyOn(store, 'subscribe');
    const getSnapshot = vi.spyOn(store, 'getSnapshot');

    const html = renderToString(<Probe />);

    expect(html).toContain('anonymous');
    expect(html).not.toContain('authenticated');
    expect(html).not.toContain('Test Operator');
    expect(html).not.toContain('operator@example.test');
    expect(html).not.toContain('synthetic-access-token');
    expect(html).not.toContain('synthetic-password');
    expect(subscribe).not.toHaveBeenCalled();
    expect(getSnapshot).not.toHaveBeenCalled();

    expect(store.getSnapshot().status).toBe('authenticated');
    expect(store.getAccessToken()).toBe('synthetic-access-token');
  });

  it('reacts to login and logout without exposing tokens', async () => {
    const { Probe, store } = fixture();

    render(<Probe />);

    expect(screen.getByRole('status')).toHaveTextContent('anonymous');

    await act(async () => {
      await store.login({
        email: 'operator@example.test',
        password: 'synthetic-password',
      });
    });

    expect(screen.getByRole('status')).toHaveTextContent('authenticated');
    expect(screen.getByText('Test Operator')).toBeInTheDocument();
    expect(screen.queryByText('synthetic-access-token')).not.toBeInTheDocument();

    await act(async () => {
      await store.logout();
    });

    expect(screen.getByRole('status')).toHaveTextContent('anonymous');
    expect(screen.queryByText('Test Operator')).not.toBeInTheDocument();
  });

  it('removes protected identity presentation after external invalidation', async () => {
    const { Probe, store, journal, notify } = fixture();

    render(<Probe />);

    await act(async () => {
      await store.login({
        email: 'operator@example.test',
        password: 'synthetic-password',
      });
    });

    expect(screen.getByText('Test Operator')).toBeInTheDocument();

    act(() => {
      journal.write({
        generation: 'replacement-generation',
        status: 'signed-out',
      });

      notify();
    });

    expect(screen.getByRole('status')).toHaveTextContent('anonymous');
    expect(screen.queryByText('Test Operator')).not.toBeInTheDocument();
    expect(store.getAccessToken()).toBeNull();
  });

  it('unsubscribes from session signals when React unmounts', () => {
    const { Probe, unsubscribe } = fixture();

    const view = render(<Probe />);

    view.unmount();

    expect(unsubscribe).toHaveBeenCalledTimes(1);
  });
});

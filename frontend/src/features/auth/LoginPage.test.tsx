import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { AuthApi } from './authApi';
import { ApiError } from '../../shared/api/ApiError';
import { createCoordinatedSession } from './coordinatedSession';
import { createSessionJournal } from './sessionJournal';
import { createReactiveSession } from './reactiveSession';
import { LoginPage } from './LoginPage';

function fixture() {
  let raw: string | null = null;

  const response = {
    accessToken: 'synthetic-access-token',
    tokenType: 'Bearer',
    expiresIn: 900,
    userId: '00000000-0000-4000-8000-000000000001',
    fullName: 'Test Operator',
    email: 'operator@example.test',
    role: 'ADMIN',
  } as const;

  const api = {
    getCsrf: vi.fn<AuthApi['getCsrf']>().mockResolvedValue({
      headerName: 'X-XSRF-TOKEN',
      token: 'synthetic-csrf',
    }),
    login: vi.fn<AuthApi['login']>().mockResolvedValue(response),
    refresh: vi.fn<AuthApi['refresh']>().mockResolvedValue(response),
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

  const store = createReactiveSession({
    session,
    signals: { subscribe: () => () => {} },
  });

  render(<LoginPage store={store} artwork="/brand/wj-lockup.svg" />);

  function submit() {
    fireEvent.change(screen.getByLabelText('Email address'), {
      target: { value: 'operator@example.test' },
    });

    fireEvent.change(screen.getByLabelText('Password', { exact: true }), {
      target: { value: 'synthetic-password' },
    });

    fireEvent.click(screen.getByRole('button', { name: 'Sign in to workspace' }));
  }

  return { api, store, submit, response };
}

describe('premium login interface', () => {
  it('renders the institutional artwork and both access paths', () => {
    const { api } = fixture();

    expect(screen.getByRole('heading', { name: 'Intelligence in motion.' })).toBeInTheDocument();

    expect(screen.getByRole('heading', { name: 'Secure Workspace' })).toBeInTheDocument();

    expect(screen.getByRole('heading', { name: 'Explore Live Demo' })).toBeInTheDocument();

    expect(screen.getByRole('img')).toHaveAttribute('src', '/brand/wj-lockup.svg');
    expect(api.login).not.toHaveBeenCalled();
  });

  it('keeps the demo disabled until isolated provisioning exists', () => {
    fixture();

    expect(screen.getByRole('button', { name: 'Enter Live Demo' })).toBeDisabled();
  });

  it('uses accessible labels and required credentials', () => {
    fixture();

    expect(screen.getByLabelText('Email address')).toBeRequired();
    expect(screen.getByLabelText('Password', { exact: true })).toBeRequired();
    expect(screen.getByLabelText('Email address')).toHaveAttribute('autocomplete', 'username');
  });

  it('toggles password visibility', () => {
    fixture();

    const password = screen.getByLabelText('Password', { exact: true });

    expect(password).toHaveAttribute('type', 'password');

    fireEvent.click(screen.getByRole('button', { name: 'Show password' }));
    expect(password).toHaveAttribute('type', 'text');

    fireEvent.click(screen.getByRole('button', { name: 'Hide password' }));
    expect(password).toHaveAttribute('type', 'password');
  });

  it('submits credentials through the coordinated session manager', async () => {
    const { api, submit } = fixture();

    submit();

    expect(await screen.findByText('Authenticated session')).toBeInTheDocument();

    expect(api.login).toHaveBeenCalledWith(
      {
        email: 'operator@example.test',
        password: 'synthetic-password',
      },
      'synthetic-csrf',
    );

    expect(screen.getByText('Test Operator')).toBeInTheDocument();
    expect(screen.queryByText('synthetic-access-token')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Password', { exact: true })).not.toBeInTheDocument();
  });

  it('displays safe errors and clears the submitted password', async () => {
    const { api, submit } = fixture();

    api.login.mockRejectedValueOnce(new ApiError('unauthorized'));

    submit();

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password.');

    expect(screen.getByLabelText('Password', { exact: true })).toHaveValue('');
  });

  it('blocks duplicate submissions during authentication', async () => {
    const { api, submit, response } = fixture();

    let complete!: (value: typeof response) => void;

    api.login.mockReturnValueOnce(
      new Promise((resolve) => {
        complete = resolve;
      }),
    );

    submit();

    try {
      await waitFor(() => {
        expect(api.login).toHaveBeenCalledTimes(1);
      });

      expect(screen.getByRole('button', { name: 'Please wait...' })).toBeDisabled();

      expect(screen.getByLabelText('Email address')).toBeDisabled();

      fireEvent.click(screen.getByRole('button', { name: 'Please wait...' }));

      expect(api.login).toHaveBeenCalledTimes(1);
    } finally {
      await act(async () => {
        complete(response);
      });
    }

    expect(await screen.findByText('Authenticated session')).toBeInTheDocument();
  });

  it('ends an authenticated session through the actual session adapter', async () => {
    const { api, store, submit } = fixture();

    submit();

    await screen.findByText('Authenticated session');

    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(await screen.findByRole('button', { name: 'Sign in to workspace' })).toBeInTheDocument();

    expect(api.logout).toHaveBeenCalledWith('synthetic-csrf');
    expect(store.getAccessToken()).toBeNull();
  });

  it('does not present failed sign-out as confirmed remote logout', async () => {
    const { api, submit } = fixture();

    submit();

    await screen.findByText('Authenticated session');

    api.logout.mockRejectedValueOnce(new ApiError('network'));

    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Server sign-out was not confirmed.',
    );

    expect(screen.getByRole('button', { name: 'End previous session' })).toBeInTheDocument();
  });

  it('allows explicit recovery by ending an uncertain session', async () => {
    const { api, store, submit } = fixture();

    api.login.mockRejectedValueOnce(new ApiError('timeout'));

    submit();

    await screen.findByRole('alert');

    fireEvent.click(screen.getByRole('button', { name: 'End previous session' }));

    await waitFor(() => {
      expect(store.getSnapshot().status).toBe('anonymous');
    });

    expect(api.logout).toHaveBeenCalledTimes(1);
  });
});

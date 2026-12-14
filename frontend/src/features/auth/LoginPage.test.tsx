import type { HttpClient } from '../../shared/api/httpClient';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { AuthApi } from './authApi';
import { ApiError } from '../../shared/api/ApiError';
import { createCoordinatedSession } from './coordinatedSession';
import { createSessionJournal } from './sessionJournal';
import { createReactiveSession } from './reactiveSession';
import { LoginPage } from './LoginPage';

function fixture() {
  localStorage.removeItem('wj-logistics-language-v1');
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

  const client = { request: vi.fn<HttpClient['request']>().mockResolvedValue([]) };

  render(<LoginPage store={store} artwork="/brand/wj-lockup.svg" client={client} />);

  function submit() {
    fireEvent.change(screen.getByLabelText('Email address'), {
      target: { value: 'operator@example.test' },
    });

    fireEvent.change(screen.getByLabelText('Password', { exact: true }), {
      target: { value: 'synthetic-password' },
    });

    fireEvent.click(screen.getByRole('button', { name: 'Sign in to workspace' }));
  }

  return { api, store, submit, response, client };
}

describe('premium login interface', () => {
  it('renders the institutional artwork and both access paths', () => {
    const { api } = fixture();

    expect(screen.getByRole('heading', { name: 'Intelligence in motion.' })).toBeInTheDocument();

    expect(screen.getByRole('heading', { name: 'Secure Workspace' })).toBeInTheDocument();

    expect(screen.getByRole('link', { name: 'Explore Live Demo' })).toHaveAttribute(
      'href',
      '/demo',
    );

    expect(screen.getByRole('img')).toHaveAttribute('src', '/brand/wj-lockup.svg');
    expect(api.login).not.toHaveBeenCalled();
  });

  it('links only to demo availability information', () => {
    fixture();

    expect(screen.getByRole('link', { name: 'Explore Live Demo' })).toHaveAttribute(
      'href',
      '/demo',
    );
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

describe('workspace localization', () => {
  it('switches languages without submitting authentication', () => {
    const { api } = fixture();

    fireEvent.click(screen.getByRole('button', { name: /^PT$/ }));
    expect(screen.getByRole('heading', { name: 'Área Segura' })).toBeInTheDocument();
    expect(screen.getByLabelText('Senha', { exact: true })).toBeRequired();
    expect(document.documentElement.lang).toBe('pt');
    expect(localStorage.getItem('wj-logistics-language-v1')).toBe('pt');

    fireEvent.click(screen.getByRole('button', { name: /^ES$/ }));
    expect(screen.getByLabelText('Contraseña', { exact: true })).toBeRequired();

    fireEvent.click(screen.getByRole('button', { name: /^EN$/ }));
    expect(screen.getByLabelText('Password', { exact: true })).toBeRequired();
    expect(api.login).not.toHaveBeenCalled();
  });

  it('translates existing safe authentication errors', async () => {
    const { api, submit } = fixture();

    api.login.mockRejectedValueOnce(new ApiError('unauthorized'));
    submit();

    await screen.findByRole('alert');

    fireEvent.click(screen.getByRole('button', { name: /^PT$/ }));
    expect(screen.getByRole('alert')).toHaveTextContent('E-mail ou senha inválidos.');

    fireEvent.click(screen.getByRole('button', { name: /^ES$/ }));
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Correo electrónico o contraseña incorrectos.',
    );

    fireEvent.click(screen.getByRole('button', { name: /^EN$/ }));
    expect(screen.getByRole('alert')).toHaveTextContent('Invalid email or password.');
  });
});

describe('authenticated operations workspace', () => {
  it('opens the control center and reads fleet data after signing in', async () => {
    const { submit, client } = fixture();
    client.request.mockResolvedValueOnce([
      {
        id: 'vehicle-1',
        licensePlate: '1234 ABC',
        manufacturer: 'Volvo',
        model: 'FH16',
        mileage: 120000,
        status: 'AVAILABLE',
      },
    ]);
    submit();
    expect(await screen.findByRole('rowheader', { name: '1234 ABC' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Operations Control Center' })).toBeInTheDocument();
    expect(client.request).toHaveBeenCalledWith('/api/v1/vehicles', {
      accessToken: 'synthetic-access-token',
    });
    expect(screen.queryByLabelText('Password', { exact: true })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'PT' }));
    expect(screen.getByRole('heading', { name: 'Central de Operações' })).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('pt');
    expect(localStorage.getItem('wj-logistics-language-v1')).toBe('pt');
    fireEvent.click(screen.getByRole('button', { name: 'Sair' }));
    expect(await screen.findByLabelText('Senha', { exact: true })).toBeInTheDocument();
    expect(screen.queryByText('1234 ABC')).not.toBeInTheDocument();
  });

  it('keeps drivers signed in without requesting fleet records', async () => {
    const { submit, client, api, response } = fixture();
    api.login.mockResolvedValueOnce({ ...response, role: 'DRIVER' });
    submit();
    expect(
      await screen.findByText('Your role does not have access to fleet records.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Test Operator')).toBeInTheDocument();
    expect(client.request).not.toHaveBeenCalled();
  });
});

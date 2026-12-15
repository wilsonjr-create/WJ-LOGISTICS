import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { HttpClient } from '../../shared/api/httpClient';
import type { ReactiveSession } from '../auth/reactiveSession';
import type { SessionUser } from '../auth/sessionManager';
import type { Language } from '../institutional/content';
import { ControlCenter } from './ControlCenter';
import { ApiError, classifyStatus } from '../../shared/api/ApiError';

const vehicles = [
  {
    id: 'vehicle-1',
    licensePlate: '1234 ABC',
    manufacturer: 'Volvo',
    model: 'FH16',
    mileage: 120000,
    status: 'AVAILABLE',
  },
  {
    id: 'vehicle-2',
    licensePlate: '5678 DEF',
    manufacturer: 'Scania',
    model: 'R450',
    mileage: 90000,
    status: 'IN_TRANSIT',
  },
  {
    id: 'vehicle-3',
    licensePlate: '9012 GHI',
    manufacturer: 'DAF',
    model: 'XF',
    mileage: 75000,
    status: 'IN_MAINTENANCE',
  },
];

function deferred() {
  let resolve!: (value: unknown) => void;
  let reject!: (reason: unknown) => void;
  const promise = new Promise<unknown>((complete, fail) => {
    resolve = complete;
    reject = fail;
  });
  return { promise, resolve, reject };
}

function fixture({
  result = vehicles,
  role = 'ADMIN',
  token = 'synthetic-access-token',
  implementation,
  dispatches = [],
}: {
  dispatches?: unknown;
  result?: unknown;
  role?: SessionUser['role'];
  token?: string | null;
  implementation?: HttpClient['request'];
} = {}) {
  const user: SessionUser = {
    userId: 'operator-1',
    fullName: 'Test Operator',
    email: 'operator@example.test',
    role,
  };
  const request = vi.fn<HttpClient['request']>();
  if (implementation) request.mockImplementation(implementation);
  else request.mockResolvedValue(result);
  const dispatchRequest = vi.fn<HttpClient['request']>().mockResolvedValue(dispatches);

  const client: HttpClient = {
    request(path, options) {
      if (path === '/api/v1/dispatches' && (options?.method ?? 'GET') === 'GET') {
        return dispatchRequest(path, options);
      }

      return request(path, options);
    },
  };
  const store = {
    getSnapshot: vi
      .fn<ReactiveSession['getSnapshot']>()
      .mockReturnValue({ status: 'authenticated', user, expiresAt: Date.now() + 900000 }),
    subscribe: vi.fn<ReactiveSession['subscribe']>().mockReturnValue(() => {}),
    getAccessToken: vi.fn<ReactiveSession['getAccessToken']>().mockReturnValue(token),
    login: vi.fn<ReactiveSession['login']>().mockResolvedValue(undefined),
    refresh: vi.fn<ReactiveSession['refresh']>().mockResolvedValue(undefined),
    logout: vi.fn<ReactiveSession['logout']>().mockResolvedValue(undefined),
  } satisfies ReactiveSession;
  const props = {
    store,
    client,
    user,
    language: 'en' as Language,
    busy: false,
    onLanguage: vi.fn<(language: Language) => void>(),
    onLogout: vi.fn<() => void>(),
  };
  const view = render(<ControlCenter {...props} />);
  return { ...view, props, request, dispatchRequest, store };
}

describe('operational control center', () => {
  it.each(['ADMIN', 'MANAGER', 'DISPATCHER', 'VIEWER'] as const)(
    'loads authenticated fleet data for %s',
    async (role) => {
      const { request } = fixture({ role });
      expect(await screen.findByRole('rowheader', { name: '1234 ABC' })).toBeInTheDocument();
      expect(screen.getByRole('cell', { name: 'Volvo FH16' })).toBeInTheDocument();
      expect(screen.getByRole('cell', { name: '120,000 km' })).toBeInTheDocument();
      expect(request).toHaveBeenCalledWith('/api/v1/vehicles', {
        accessToken: 'synthetic-access-token',
      });
      expect(screen.queryByText('synthetic-access-token')).not.toBeInTheDocument();
      expect(
        within(screen.getByRole('article', { name: 'Total vehicles' })).getByText('3'),
      ).toBeInTheDocument();
      for (const label of ['Available', 'In transit', 'Unavailable']) {
        expect(
          within(screen.getByRole('article', { name: label })).getByText('1'),
        ).toBeInTheDocument();
      }
    },
  );

  it('keeps totals unknown while loading and shows an actual empty fleet', async () => {
    const pending = deferred();
    fixture({ implementation: () => pending.promise });
    expect(screen.getByRole('status')).toHaveTextContent('Loading fleet...');
    expect(screen.getByRole('button', { name: 'Refresh fleet' })).toBeDisabled();
    expect(
      within(screen.getByRole('article', { name: 'Total vehicles' })).getByText('—'),
    ).toBeInTheDocument();
    await act(async () => {
      pending.resolve([]);
    });
    expect(screen.getByRole('status')).toHaveTextContent('No vehicles registered.');
    expect(
      within(screen.getByRole('article', { name: 'Total vehicles' })).getByText('0'),
    ).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('refreshes using the current in-memory token and replaces the previous rows', async () => {
    const { request, store } = fixture();
    await screen.findByRole('rowheader', { name: '1234 ABC' });
    const next = deferred();
    request.mockReturnValueOnce(next.promise);
    store.getAccessToken.mockReturnValue('renewed-token');
    fireEvent.click(screen.getByRole('button', { name: 'Refresh fleet' }));
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Loading fleet...');
    expect(request).toHaveBeenLastCalledWith('/api/v1/vehicles', { accessToken: 'renewed-token' });
    await act(async () => {
      next.resolve([]);
    });
    expect(screen.getByRole('status')).toHaveTextContent('No vehicles registered.');
    expect(request).toHaveBeenCalledTimes(2);
  });

  it('reports a failed request without fabricated totals and allows retry', async () => {
    const { request } = fixture({ implementation: () => Promise.reject(new Error('Offline')) });
    expect(await screen.findByRole('alert')).toHaveTextContent('Unable to load fleet');
    expect(
      within(screen.getByRole('article', { name: 'Total vehicles' })).getByText('—'),
    ).toBeInTheDocument();
    request.mockResolvedValueOnce(vehicles);
    fireEvent.click(screen.getByRole('button', { name: 'Refresh fleet' }));
    expect(await screen.findByRole('rowheader', { name: '1234 ABC' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it.each([
    { label: 'an object instead of a list', result: {} },
    { label: 'a missing record', result: [null] },
    { label: 'negative mileage', result: [{ ...vehicles[0], mileage: -1 }] },
    { label: 'an unknown status', result: [{ ...vehicles[0], status: 'UNKNOWN' }] },
  ])('rejects $label from the API', async ({ result }) => {
    fixture({ result });
    expect(await screen.findByRole('alert')).toHaveTextContent('Unable to load fleet');
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('does not read fleet records for a driver', () => {
    const { request, store } = fixture({ role: 'DRIVER' });
    expect(screen.getByRole('status')).toHaveTextContent(
      'Your role does not have access to fleet records.',
    );
    expect(request).not.toHaveBeenCalled();
    expect(store.getAccessToken).not.toHaveBeenCalled();
    expect(screen.queryByRole('article')).not.toBeInTheDocument();
  });

  it('does not send an unauthenticated request when the session has expired', async () => {
    const { request } = fixture({ token: null });
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Session unavailable. Sign out and sign in again.',
    );
    expect(request).not.toHaveBeenCalled();
  });

  it('keeps language and logout actions connected to the existing workspace', async () => {
    const { props, rerender } = fixture();
    await screen.findByRole('rowheader', { name: '1234 ABC' });
    fireEvent.click(screen.getByRole('button', { name: 'PT' }));
    expect(props.onLanguage).toHaveBeenCalledWith('pt');
    rerender(<ControlCenter {...props} language="pt" />);
    expect(screen.getByRole('heading', { name: 'Central de Operações' })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: 'Em manutenção' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'PT' })).toHaveAttribute('aria-pressed', 'true');
    fireEvent.click(screen.getByRole('button', { name: 'ES' }));
    expect(props.onLanguage).toHaveBeenLastCalledWith('es');
    rerender(<ControlCenter {...props} language="es" />);
    expect(screen.getByRole('heading', { name: 'Centro de Operaciones' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar sesión' }));
    expect(props.onLogout).toHaveBeenCalledTimes(1);
    rerender(<ControlCenter {...props} busy />);
    expect(screen.getByRole('button', { name: 'Sign out' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Refresh fleet' })).toBeDisabled();
  });

  it('ignores an old user request after the active user changes', async () => {
    const previous = deferred();
    const { props, rerender, request } = fixture({ implementation: () => previous.promise });
    request.mockResolvedValueOnce([]);
    rerender(<ControlCenter {...props} user={{ ...props.user, userId: 'operator-2' }} />);
    expect(await screen.findByText('No vehicles registered.')).toBeInTheDocument();
    await act(async () => {
      previous.resolve(vehicles);
    });
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('No vehicles registered.');
  });

  it.each(['resolve', 'reject'] as const)(
    'ignores a request that finishes with %s after unmount',
    async (outcome) => {
      const pending = deferred();
      const { unmount } = fixture({ implementation: () => pending.promise });
      unmount();
      await act(async () => {
        if (outcome === 'resolve') pending.resolve(vehicles);
        else pending.reject(new Error('Offline'));
      });
      expect(screen.queryByRole('table')).not.toBeInTheDocument();
      expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    },
  );
});

describe('vehicle registration', () => {
  function fillRegistration() {
    const entries = [
      ['License plate', '4321 XYZ'],
      ['Manufacturer', 'Volvo'],
      ['Model', 'FH16'],
      ['Manufacturing year', '2025'],
      ['Load capacity (kg)', '24000'],
      ['Mileage (km)', '15000'],
    ];

    for (const [name, value] of entries) {
      fireEvent.change(screen.getByLabelText(name!), { target: { value } });
    }
  }

  it('registers a vehicle and reloads the fleet', async () => {
    const { request } = fixture({ role: 'MANAGER', result: [] });
    await screen.findByText('No vehicles registered.');
    const created = { ...vehicles[0], licensePlate: '4321 XYZ' };
    request.mockResolvedValueOnce(created).mockResolvedValueOnce([created]);

    fillRegistration();
    fireEvent.submit(screen.getByRole('form', { name: 'Register vehicle' }));

    expect(await screen.findByRole('rowheader', { name: '4321 XYZ' })).toBeInTheDocument();
    expect(request).toHaveBeenCalledWith('/api/v1/vehicles', {
      method: 'POST',
      accessToken: 'synthetic-access-token',
      body: {
        licensePlate: '4321 XYZ',
        manufacturer: 'Volvo',
        model: 'FH16',
        manufacturingYear: 2025,
        type: 'TRUCK',
        loadCapacityKg: 24000,
        mileage: 15000,
      },
    });
  });

  it.each(['VIEWER', 'DISPATCHER'] as const)('restricts registration for %s', async (role) => {
    fixture({ role });
    await screen.findByRole('rowheader', { name: '1234 ABC' });
    expect(screen.queryByRole('form', { name: 'Register vehicle' })).not.toBeInTheDocument();
  });

  it('rejects invalid registration data', async () => {
    const { request } = fixture({ result: [] });
    await screen.findByText('No vehicles registered.');
    fireEvent.submit(screen.getByRole('form', { name: 'Register vehicle' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Please check');
    expect(request).toHaveBeenCalledTimes(1);
  });

  it('preserves the form after a failed registration', async () => {
    const { request } = fixture({ result: [] });
    await screen.findByText('No vehicles registered.');
    request.mockRejectedValueOnce(new Error('Offline'));
    fillRegistration();
    fireEvent.submit(screen.getByRole('form', { name: 'Register vehicle' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Registration could not be confirmed',
    );
    expect(screen.getByLabelText('License plate')).toHaveValue('4321 XYZ');
  });
});

describe('vehicle operational management', () => {
  it.each([
    ['AVAILABLE', 'start-trip', 'IN_TRANSIT', 'Finish trip'],
    ['IN_TRANSIT', 'finish-trip', 'AVAILABLE', 'Start trip'],
    ['AVAILABLE', 'start-maintenance', 'IN_MAINTENANCE', 'Finish maintenance'],
    ['IN_MAINTENANCE', 'finish-maintenance', 'AVAILABLE', 'Start maintenance'],
    ['AVAILABLE', 'mark-out-of-service', 'OUT_OF_SERVICE', 'Restore service'],
    ['OUT_OF_SERVICE', 'restore-service', 'AVAILABLE', 'Start trip'],
    ['AVAILABLE', 'deactivate', 'INACTIVE', 'Reactivate'],
    ['INACTIVE', 'reactivate', 'AVAILABLE', 'Deactivate'],
  ])('supports %s / %s', async (status, action, nextStatus, nextAction) => {
    const vehicle = { ...vehicles[0], status };
    const updated = { ...vehicle, status: nextStatus };
    const { request } = fixture({ role: 'MANAGER', result: [vehicle] });

    const row = (await screen.findByRole('rowheader', { name: '1234 ABC' })).closest('tr')!;
    const controls = within(row);

    request.mockResolvedValueOnce(updated).mockResolvedValueOnce([updated]);

    fireEvent.change(controls.getByRole('combobox', { name: 'Operation' }), {
      target: { value: action },
    });

    await act(async () => {
      fireEvent.submit(controls.getByRole('form', { name: 'Operation' }));
    });

    expect(request).toHaveBeenCalledWith(`/api/v1/vehicles/vehicle-1/${action}`, {
      method: 'PATCH',
      accessToken: 'synthetic-access-token',
    });

    expect(request).toHaveBeenCalledTimes(3);
    expect(await screen.findByRole('option', { name: nextAction })).toBeInTheDocument();
  });

  it('updates vehicle mileage and reloads the fleet', async () => {
    const { request } = fixture();
    const row = (await screen.findByRole('rowheader', { name: '1234 ABC' })).closest('tr')!;
    const controls = within(row);

    const updated = { ...vehicles[0], mileage: 125000 };
    request.mockResolvedValueOnce(updated).mockResolvedValueOnce([updated]);

    fireEvent.change(controls.getByLabelText('New mileage (km)'), {
      target: { value: '125000' },
    });

    fireEvent.submit(controls.getByRole('form', { name: 'Operation' }));

    expect(await screen.findByText('125,000 km')).toBeInTheDocument();
    expect(request).toHaveBeenCalledWith('/api/v1/vehicles/vehicle-1/mileage', {
      method: 'PATCH',
      accessToken: 'synthetic-access-token',
      body: { mileage: 125000 },
    });
  });

  it('rejects decreasing mileage', async () => {
    const { request } = fixture();
    const row = (await screen.findByRole('rowheader', { name: '1234 ABC' })).closest('tr')!;
    const controls = within(row);

    fireEvent.change(controls.getByLabelText('New mileage (km)'), {
      target: { value: '1' },
    });

    fireEvent.submit(controls.getByRole('form', { name: 'Operation' }));

    expect(controls.getByRole('alert')).toHaveTextContent('Mileage cannot decrease');
    expect(request).toHaveBeenCalledTimes(1);
  });

  it('blocks mutations without a valid session', async () => {
    const { request, store } = fixture();
    const row = (await screen.findByRole('rowheader', { name: '1234 ABC' })).closest('tr')!;

    store.getAccessToken.mockReturnValue(null);
    fireEvent.submit(within(row).getByRole('form', { name: 'Operation' }));

    expect(within(row).getByRole('alert')).toHaveTextContent('Session unavailable');
    expect(request).toHaveBeenCalledTimes(1);
  });

  it('reports failed updates without changing the vehicle', async () => {
    const { request } = fixture();
    const row = (await screen.findByRole('rowheader', { name: '1234 ABC' })).closest('tr')!;

    request.mockRejectedValueOnce(new Error('Offline'));
    fireEvent.submit(within(row).getByRole('form', { name: 'Operation' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Operation not confirmed');
    expect(within(row).getByText('120,000 km')).toBeInTheDocument();
    expect(within(row).getByRole('button', { name: 'Apply' })).toBeDisabled();
  });

  it.each(['VIEWER', 'DISPATCHER'] as const)('protects mutation controls from %s', async (role) => {
    fixture({ role });
    await screen.findByRole('rowheader', { name: '1234 ABC' });
    expect(screen.queryByRole('columnheader', { name: 'Actions' })).not.toBeInTheDocument();
  });
});

describe('driver management', () => {
  const driver = {
    id: 'driver-1',
    employeeCode: 'DRV-001',
    fullName: 'Test Driver',
    licenseCategory: 'CE',
    licenseExpiresOn: '2031-12-14',
    status: 'AVAILABLE',
  };

  async function openDrivers(role: SessionUser['role'] = 'MANAGER', result: unknown = []) {
    const view = fixture({ role });
    await screen.findByRole('rowheader', { name: '1234 ABC' });

    view.request.mockResolvedValueOnce(result);
    fireEvent.click(screen.getByRole('button', { name: 'Driver management' }));
    return view;
  }

  function fillDriver() {
    for (const [label, value] of [
      ['Employee code', 'drv-001'],
      ['Full name', 'Test Driver'],
      ['License category', 'CE'],
      ['License expiration', '2031-12-14'],
    ]) {
      fireEvent.change(screen.getByLabelText(label!), { target: { value } });
    }
  }

  it('loads drivers only when the module is opened', async () => {
    const { request } = await openDrivers();
    expect(await screen.findByText('No drivers registered.')).toBeInTheDocument();
    expect(request).toHaveBeenCalledTimes(2);
    expect(request).toHaveBeenLastCalledWith('/api/v1/drivers', {
      accessToken: 'synthetic-access-token',
    });

    fireEvent.click(screen.getByRole('link', { name: 'Fleet management' }));
    expect(await screen.findByRole('rowheader', { name: '1234 ABC' })).toBeInTheDocument();
  });

  it('registers a driver through the authenticated API', async () => {
    const { request } = await openDrivers();
    await screen.findByText('No drivers registered.');

    request.mockResolvedValueOnce(driver).mockResolvedValueOnce([driver]);

    fillDriver();
    fireEvent.submit(screen.getByRole('form', { name: 'Register driver' }));

    expect(await screen.findByRole('rowheader', { name: 'DRV-001' })).toBeInTheDocument();
    expect(request).toHaveBeenCalledWith('/api/v1/drivers', {
      method: 'POST',
      accessToken: 'synthetic-access-token',
      body: {
        employeeCode: 'DRV-001',
        fullName: 'Test Driver',
        licenseCategory: 'CE',
        licenseExpiresOn: '2031-12-14',
      },
    });
  });

  it('updates driver status and reloads persisted records', async () => {
    const { request } = await openDrivers('MANAGER', [driver]);
    await screen.findByRole('rowheader', { name: 'DRV-001' });

    const updated = { ...driver, status: 'INACTIVE' };
    request.mockResolvedValueOnce(updated).mockResolvedValueOnce([updated]);

    fireEvent.change(screen.getByLabelText('Driver status: DRV-001'), {
      target: { value: 'INACTIVE' },
    });

    fireEvent.submit(screen.getByRole('form', { name: 'Update status: DRV-001' }));

    expect(await screen.findByRole('cell', { name: 'Inactive' })).toBeInTheDocument();
    expect(request).toHaveBeenCalledWith('/api/v1/drivers/driver-1/status', {
      method: 'PATCH',
      accessToken: 'synthetic-access-token',
      body: { status: 'INACTIVE' },
    });
  });

  it.each(['DISPATCHER', 'VIEWER'] as const)('keeps %s access read-only', async (role) => {
    await openDrivers(role, [driver]);
    await screen.findByRole('rowheader', { name: 'DRV-001' });

    expect(screen.queryByRole('form', { name: 'Register driver' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Update status' })).not.toBeInTheDocument();
  });

  it('does not expose the driver directory to DRIVER accounts', () => {
    const { request } = fixture({ role: 'DRIVER' });
    expect(screen.queryByRole('button', { name: 'Driver management' })).not.toBeInTheDocument();
    expect(request).not.toHaveBeenCalled();
  });

  it('rejects invalid registration without a mutation', async () => {
    const { request } = await openDrivers();
    await screen.findByText('No drivers registered.');
    fireEvent.submit(screen.getByRole('form', { name: 'Register driver' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Check the driver information');
    expect(request).toHaveBeenCalledTimes(2);
  });

  it('rejects malformed API records and permits refresh', async () => {
    const { request } = await openDrivers('MANAGER', [{ ...driver, status: 'UNKNOWN' }]);
    expect(await screen.findByRole('alert')).toHaveTextContent('Unable to load drivers');

    request.mockResolvedValueOnce([]);
    fireEvent.click(screen.getByRole('button', { name: 'Refresh drivers' }));
    expect(await screen.findByText('No drivers registered.')).toBeInTheDocument();
  });

  it('prevents repeated mutations after an uncertain result', async () => {
    const { request } = await openDrivers();
    await screen.findByText('No drivers registered.');

    request.mockRejectedValueOnce(new Error('Offline'));
    fillDriver();

    fireEvent.submit(screen.getByRole('form', { name: 'Register driver' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Operation not confirmed');
    expect(screen.getByRole('button', { name: 'Add driver' })).toBeDisabled();

    request.mockResolvedValueOnce([driver]);
    fireEvent.click(screen.getByRole('button', { name: 'Refresh drivers' }));
    expect(await screen.findByRole('rowheader', { name: 'DRV-001' })).toBeInTheDocument();
  });

  it('blocks registration after the access token expires', async () => {
    const { request, store } = await openDrivers();
    await screen.findByText('No drivers registered.');
    store.getAccessToken.mockReturnValue(null);

    fillDriver();
    fireEvent.submit(screen.getByRole('form', { name: 'Register driver' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Session unavailable');
    expect(request).toHaveBeenCalledTimes(2);
  });
});

describe('customer and cargo management', () => {
  const customer = {
    id: 'customer-1',
    customerCode: 'CUS-001',
    companyName: 'Iberia Test Industries',
    city: 'Zaragoza',
    countryCode: 'ES',
    status: 'ACTIVE',
  };

  const cargo = {
    id: 'cargo-1',
    reference: 'CRG-001',
    customerId: 'customer-1',
    description: 'Industrial equipment',
    weightKg: 12000,
    originCity: 'Zaragoza',
    originCountry: 'ES',
    destinationCity: 'Lyon',
    destinationCountry: 'FR',
    status: 'PENDING',
  };

  async function openCommerce(
    role: SessionUser['role'] = 'MANAGER',
    customers: unknown = [],
    orders: unknown = [],
  ) {
    const view = fixture({ role });

    await screen.findByRole('rowheader', { name: '1234 ABC' });

    view.request.mockResolvedValueOnce(customers).mockResolvedValueOnce(orders);
    fireEvent.click(screen.getByRole('button', { name: 'Customers and cargo' }));

    return view;
  }

  function fillCustomer() {
    for (const [label, value] of [
      ['Customer code', 'cus-001'],
      ['Company name', 'Iberia Test Industries'],
      ['City', 'Zaragoza'],
      ['Country code', 'es'],
    ]) {
      fireEvent.change(screen.getByLabelText(label!), { target: { value } });
    }
  }

  function fillCargo(weight = '12000') {
    for (const [label, value] of [
      ['Cargo reference', 'crg-001'],
      ['Customer', 'customer-1'],
      ['Weight (kg)', weight],
      ['Description', 'Industrial equipment'],
      ['Origin city', 'Zaragoza'],
      ['Origin country', 'es'],
      ['Destination city', 'Lyon'],
      ['Destination country', 'fr'],
    ]) {
      fireEvent.change(screen.getByLabelText(label!, { exact: true }), {
        target: { value },
      });
    }
  }

  it('loads both directories and requires an active customer for cargo', async () => {
    const { request } = await openCommerce();

    expect(await screen.findByText('No customers registered.')).toBeInTheDocument();
    expect(screen.getByText('No cargo registered.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Add cargo' })).toBeDisabled();

    expect(request).toHaveBeenCalledWith('/api/v1/customers', {
      accessToken: 'synthetic-access-token',
    });
    expect(request).toHaveBeenCalledWith('/api/v1/cargo', {
      accessToken: 'synthetic-access-token',
    });

    fireEvent.click(screen.getByRole('link', { name: 'Fleet management' }));
    expect(await screen.findByRole('rowheader', { name: '1234 ABC' })).toBeInTheDocument();
  });

  it('registers a customer and reloads both directories', async () => {
    const { request } = await openCommerce();
    await screen.findByText('No customers registered.');

    request
      .mockResolvedValueOnce(customer)
      .mockResolvedValueOnce([customer])
      .mockResolvedValueOnce([]);

    fillCustomer();
    fireEvent.submit(screen.getByRole('form', { name: 'Register customer' }));

    expect(await screen.findByRole('rowheader', { name: 'CUS-001' })).toBeInTheDocument();
    expect(request).toHaveBeenCalledWith('/api/v1/customers', {
      method: 'POST',
      accessToken: 'synthetic-access-token',
      body: {
        customerCode: 'CUS-001',
        companyName: 'Iberia Test Industries',
        city: 'Zaragoza',
        countryCode: 'ES',
      },
    });
  });

  it('registers cargo only for an active customer', async () => {
    const inactive = {
      ...customer,
      id: 'customer-2',
      customerCode: 'CUS-002',
      status: 'INACTIVE',
    };

    const { request } = await openCommerce('MANAGER', [customer, inactive]);

    await screen.findByRole('rowheader', { name: 'CUS-001' });
    expect(
      screen.queryByRole('option', { name: 'CUS-002 - Iberia Test Industries' }),
    ).not.toBeInTheDocument();

    request
      .mockResolvedValueOnce(cargo)
      .mockResolvedValueOnce([customer, inactive])
      .mockResolvedValueOnce([cargo]);

    fillCargo();
    fireEvent.submit(screen.getByRole('form', { name: 'Register cargo' }));

    expect(await screen.findByRole('rowheader', { name: 'CRG-001' })).toBeInTheDocument();

    expect(request).toHaveBeenCalledWith('/api/v1/cargo', {
      method: 'POST',
      accessToken: 'synthetic-access-token',
      body: {
        reference: 'CRG-001',
        customerId: 'customer-1',
        description: 'Industrial equipment',
        weightKg: 12000,
        originCity: 'Zaragoza',
        originCountry: 'ES',
        destinationCity: 'Lyon',
        destinationCountry: 'FR',
      },
    });
  });

  it('changes customer availability', async () => {
    const { request } = await openCommerce('MANAGER', [customer]);
    await screen.findByRole('rowheader', { name: 'CUS-001' });

    const updated = { ...customer, status: 'INACTIVE' };

    request
      .mockResolvedValueOnce(updated)
      .mockResolvedValueOnce([updated])
      .mockResolvedValueOnce([]);

    fireEvent.change(screen.getByLabelText('Status: CUS-001'), {
      target: { value: 'INACTIVE' },
    });

    fireEvent.submit(screen.getByRole('form', { name: 'Update status: CUS-001' }));

    expect(await screen.findByRole('cell', { name: 'Inactive' })).toBeInTheDocument();
    expect(request).toHaveBeenCalledWith('/api/v1/customers/customer-1/status', {
      method: 'PATCH',
      accessToken: 'synthetic-access-token',
      body: { status: 'INACTIVE' },
    });
    expect(screen.getByRole('button', { name: 'Add cargo' })).toBeDisabled();
  });

  it('cancels cargo and prevents reopening it', async () => {
    const { request } = await openCommerce('MANAGER', [customer], [cargo]);

    await screen.findByRole('rowheader', { name: 'CRG-001' });

    const updated = { ...cargo, status: 'CANCELLED' };

    request
      .mockResolvedValueOnce(updated)
      .mockResolvedValueOnce([customer])
      .mockResolvedValueOnce([updated]);

    fireEvent.change(screen.getByLabelText('Status: CRG-001'), {
      target: { value: 'CANCELLED' },
    });

    fireEvent.submit(screen.getByRole('form', { name: 'Update status: CRG-001' }));

    expect(await screen.findByRole('cell', { name: 'Cancelled' })).toBeInTheDocument();

    expect(screen.queryByRole('form', { name: 'Update status: CRG-001' })).not.toBeInTheDocument();

    expect(request).toHaveBeenCalledWith('/api/v1/cargo/cargo-1/status', {
      method: 'PATCH',
      accessToken: 'synthetic-access-token',
      body: { status: 'CANCELLED' },
    });
  });

  it.each(['VIEWER', 'DISPATCHER'] as const)('keeps %s access read-only', async (role) => {
    await openCommerce(role, [customer], [cargo]);

    await screen.findByRole('rowheader', { name: 'CRG-001' });

    expect(screen.queryByRole('form', { name: 'Register customer' })).not.toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Register cargo' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Update status' })).not.toBeInTheDocument();
  });

  it('does not expose commerce access to driver accounts', () => {
    const { request } = fixture({ role: 'DRIVER' });

    expect(screen.queryByRole('button', { name: 'Customers and cargo' })).not.toBeInTheDocument();
    expect(request).not.toHaveBeenCalled();
  });

  it('rejects invalid customer data', async () => {
    const { request } = await openCommerce();

    await screen.findByText('No customers registered.');
    fireEvent.submit(screen.getByRole('form', { name: 'Register customer' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Check the registration');
    expect(request).toHaveBeenCalledTimes(3);
  });

  it('rejects invalid cargo weight', async () => {
    const { request } = await openCommerce('MANAGER', [customer]);
    await screen.findByRole('rowheader', { name: 'CUS-001' });

    fillCargo('0');
    fireEvent.submit(screen.getByRole('form', { name: 'Register cargo' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Check the registration');
    expect(request).toHaveBeenCalledTimes(3);
  });

  it('rejects malformed records and supports refresh', async () => {
    const { request } = await openCommerce('MANAGER', [customer], [{ ...cargo, weightKg: -1 }]);

    expect(await screen.findByRole('alert')).toHaveTextContent('Unable to load');

    request.mockResolvedValueOnce([customer]).mockResolvedValueOnce([cargo]);

    fireEvent.click(screen.getByRole('button', { name: 'Refresh records' }));

    expect(await screen.findByRole('rowheader', { name: 'CRG-001' })).toBeInTheDocument();
  });

  it('blocks repeated mutations after uncertain failures', async () => {
    const { request } = await openCommerce();
    await screen.findByText('No customers registered.');

    request.mockRejectedValueOnce(new Error('Offline'));

    fillCustomer();
    fireEvent.submit(screen.getByRole('form', { name: 'Register customer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Operation not confirmed');
    expect(screen.getByRole('button', { name: 'Add customer' })).toBeDisabled();

    request.mockResolvedValueOnce([customer]).mockResolvedValueOnce([]);

    fireEvent.click(screen.getByRole('button', { name: 'Refresh records' }));

    expect(await screen.findByRole('rowheader', { name: 'CUS-001' })).toBeInTheDocument();
  });

  it('blocks mutations when the session expires', async () => {
    const { request, store } = await openCommerce();

    await screen.findByText('No customers registered.');
    store.getAccessToken.mockReturnValue(null);

    fillCustomer();
    fireEvent.submit(screen.getByRole('form', { name: 'Register customer' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Session unavailable');
    expect(request).toHaveBeenCalledTimes(3);
  });
});

describe('dispatch center', () => {
  const customer = {
    id: 'customer-1',
    companyName: 'Iberia Test Industries',
    status: 'ACTIVE',
  };

  const cargo = {
    id: 'cargo-1',
    reference: 'TEST',
    customerId: 'customer-1',
    weightKg: 1500,
    originCity: 'Zaragoza',
    originCountry: 'ES',
    destinationCity: 'Lyon',
    destinationCountry: 'FR',
    status: 'READY',
  };

  const vehicle = {
    id: 'vehicle-1',
    licensePlate: '4821 MKT',
    manufacturer: 'Volvo',
    model: 'FH16 750',
    type: 'TRUCK',
    loadCapacityKg: 24000,
    mileage: 15100,
    status: 'AVAILABLE',
  };

  const driver = {
    id: 'driver-1',
    employeeCode: 'DRV-001',
    fullName: 'Carlos Mendoza',
    licenseCategory: 'CE',
    licenseExpiresOn: '2099-12-31',
    status: 'AVAILABLE',
  };

  const dispatch = {
    id: 'dispatch-1',
    reference: 'DSP-001',
    cargoId: 'cargo-1',
    vehicleId: 'vehicle-1',
    driverId: 'driver-1',
    status: 'PLANNED',
    createdAt: '2026-12-14T20:00:00Z',
  };

  function queue(
    view: ReturnType<typeof fixture>,
    records: {
      dispatches?: unknown[];
      vehicles?: unknown[];
      drivers?: unknown[];
      cargo?: unknown[];
    } = {},
  ) {
    view.dispatchRequest.mockResolvedValueOnce(records.dispatches ?? []);

    view.request
      .mockResolvedValueOnce([customer])
      .mockResolvedValueOnce(records.cargo ?? [cargo])
      .mockResolvedValueOnce(records.vehicles ?? [vehicle])
      .mockResolvedValueOnce(records.drivers ?? [driver]);
  }

  async function open(
    role: SessionUser['role'] = 'MANAGER',
    records: Parameters<typeof queue>[1] = {},
  ) {
    const view = fixture({ role });
    await screen.findByRole('rowheader', { name: '1234 ABC' });

    queue(view, records);
    fireEvent.click(screen.getByRole('button', { name: 'Dispatch center' }));

    return view;
  }

  function fill() {
    for (const [label, value] of [
      ['Dispatch reference', 'dsp-001'],
      ['Cargo', 'cargo-1'],
      ['Vehicle', 'vehicle-1'],
      ['Driver', 'driver-1'],
    ]) {
      fireEvent.change(screen.getByLabelText(label!), {
        target: { value },
      });
    }
  }

  it('plans an authenticated dispatch and reloads reservations', async () => {
    const view = await open();
    await screen.findByText('No dispatches registered.');

    view.request.mockResolvedValueOnce(dispatch);
    queue(view, { dispatches: [dispatch] });

    fill();
    fireEvent.submit(screen.getByRole('form', { name: 'Plan dispatch' }));

    expect(await screen.findByRole('rowheader', { name: 'DSP-001' })).toBeInTheDocument();

    expect(view.request).toHaveBeenCalledWith('/api/v1/dispatches', {
      method: 'POST',
      accessToken: 'synthetic-access-token',
      body: {
        reference: 'DSP-001',
        cargoId: 'cargo-1',
        vehicleId: 'vehicle-1',
        driverId: 'driver-1',
      },
    });

    expect(within(screen.getByLabelText('Cargo')).getAllByRole('option')).toHaveLength(1);
    expect(within(screen.getByLabelText('Driver')).getAllByRole('option')).toHaveLength(1);
  });

  it('excludes insufficient vehicles and ineligible drivers', async () => {
    await open('MANAGER', {
      vehicles: [{ ...vehicle, loadCapacityKg: 100 }],
      drivers: [
        { ...driver, licenseCategory: 'B' },
        { ...driver, id: 'driver-2', licenseExpiresOn: '2000-01-01' },
      ],
    });

    await screen.findByText('No dispatches registered.');

    fireEvent.change(screen.getByLabelText('Cargo'), {
      target: { value: 'cargo-1' },
    });

    expect(within(screen.getByLabelText('Vehicle')).getAllByRole('option')).toHaveLength(1);
    expect(within(screen.getByLabelText('Driver')).getAllByRole('option')).toHaveLength(1);
    expect(screen.getByRole('button', { name: 'Plan dispatch' })).toBeDisabled();
  });

  it('starts a planned dispatch', async () => {
    const view = await open('MANAGER', { dispatches: [dispatch] });
    await screen.findByRole('rowheader', { name: 'DSP-001' });

    const updated = { ...dispatch, status: 'IN_TRANSIT' };
    view.request.mockResolvedValueOnce(updated);

    queue(view, {
      dispatches: [updated],
      vehicles: [{ ...vehicle, status: 'IN_TRANSIT' }],
      drivers: [{ ...driver, status: 'UNAVAILABLE' }],
    });

    fireEvent.click(screen.getByRole('button', { name: 'Start trip' }));

    expect(await screen.findByRole('form', { name: 'Complete trip: DSP-001' })).toBeInTheDocument();

    expect(view.request).toHaveBeenCalledWith('/api/v1/dispatches/dispatch-1/start', {
      method: 'PATCH',
      accessToken: 'synthetic-access-token',
    });
  });

  it('completes a dispatch and records final mileage', async () => {
    const view = await open('MANAGER', {
      dispatches: [{ ...dispatch, status: 'IN_TRANSIT' }],
      vehicles: [{ ...vehicle, status: 'IN_TRANSIT' }],
      drivers: [{ ...driver, status: 'UNAVAILABLE' }],
    });

    await screen.findByRole('rowheader', { name: 'DSP-001' });

    const updated = { ...dispatch, status: 'COMPLETED' };
    view.request.mockResolvedValueOnce(updated);

    queue(view, {
      dispatches: [updated],
      vehicles: [{ ...vehicle, mileage: 16400 }],
      cargo: [{ ...cargo, status: 'DELIVERED' }],
    });

    fireEvent.change(screen.getByLabelText('Final mileage (km)'), {
      target: { value: '16400' },
    });

    fireEvent.submit(screen.getByRole('form', { name: 'Complete trip: DSP-001' }));

    expect(await screen.findByRole('cell', { name: 'Completed' })).toBeInTheDocument();

    expect(view.request).toHaveBeenCalledWith('/api/v1/dispatches/dispatch-1/complete', {
      method: 'PATCH',
      accessToken: 'synthetic-access-token',
      body: { mileage: 16400 },
    });
  });

  it('rejects decreasing final mileage', async () => {
    const view = await open('MANAGER', {
      dispatches: [{ ...dispatch, status: 'IN_TRANSIT' }],
    });

    await screen.findByRole('rowheader', { name: 'DSP-001' });

    fireEvent.change(screen.getByLabelText('Final mileage (km)'), {
      target: { value: '1' },
    });

    fireEvent.submit(screen.getByRole('form', { name: 'Complete trip: DSP-001' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Check the dispatch');
    expect(view.request).toHaveBeenCalledTimes(5);
    expect(view.dispatchRequest).toHaveBeenCalledTimes(2);
  });

  it('cancels a planned dispatch and restores resource selection', async () => {
    const view = await open('MANAGER', { dispatches: [dispatch] });
    await screen.findByRole('rowheader', { name: 'DSP-001' });

    const updated = { ...dispatch, status: 'CANCELLED' };
    view.request.mockResolvedValueOnce(updated);
    queue(view, { dispatches: [updated] });

    fireEvent.click(screen.getByRole('button', { name: 'Cancel dispatch' }));

    expect(await screen.findByRole('cell', { name: 'Cancelled' })).toBeInTheDocument();
    expect(within(screen.getByLabelText('Cargo')).getAllByRole('option')).toHaveLength(2);
  });

  it.each(['VIEWER', 'DISPATCHER'] as const)('keeps %s access read-only', async (role) => {
    await open(role, { dispatches: [dispatch] });
    await screen.findByRole('rowheader', { name: 'DSP-001' });

    expect(screen.queryByRole('form', { name: 'Plan dispatch' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Start trip' })).not.toBeInTheDocument();
  });

  it('blocks uncertain mutations until refresh', async () => {
    const view = await open('MANAGER', { dispatches: [dispatch] });
    await screen.findByRole('rowheader', { name: 'DSP-001' });

    view.request.mockRejectedValueOnce(new Error('Offline'));
    fireEvent.click(screen.getByRole('button', { name: 'Start trip' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Operation not confirmed');
    expect(screen.getByRole('button', { name: 'Start trip' })).toBeDisabled();

    queue(view, { dispatches: [dispatch] });
    fireEvent.click(screen.getByRole('button', { name: 'Refresh dispatches' }));

    expect(await screen.findByRole('button', { name: 'Start trip' })).toBeEnabled();
  });

  it('rejects malformed dispatch records', async () => {
    await open('MANAGER', {
      dispatches: [{ ...dispatch, status: 'INVALID' }],
    });

    expect(await screen.findByRole('alert')).toHaveTextContent('Unable to load');
  });
});

describe('operational intelligence', () => {
  const daily = Array.from({ length: 30 }, (_, index) => ({
    date: new Date(Date.UTC(2026, 10, 16 + index)).toISOString().slice(0, 10),
    completed: index === 29 ? 1 : 0,
    weightKg: index === 29 ? 1500 : 0,
  }));

  const snapshot = {
    generatedAt: '2026-12-15T12:00:00Z',
    timeZone: 'Europe/Madrid',
    fromDate: '2026-11-16',
    toDate: '2026-12-15',
    fleet: {
      total: 4,
      nonInactive: 3,
      available: 1,
      allocated: 2,
      utilizationPercent: 66.67,
    },
    drivers: {
      total: 3,
      available: 1,
      reserved: 2,
    },
    dispatches: {
      planned: 1,
      inTransit: 1,
      completed: 5,
      cancelled: 2,
    },
    deliveries: {
      completed: 1,
      weightKg: 1500,
      averageDurationSeconds: 120,
    },
    daily,
  };

  const empty = {
    ...snapshot,
    fleet: {
      total: 0,
      nonInactive: 0,
      available: 0,
      allocated: 0,
      utilizationPercent: 0,
    },
    drivers: { total: 0, available: 0, reserved: 0 },
    dispatches: { planned: 0, inTransit: 0, completed: 0, cancelled: 0 },
    deliveries: { completed: 0, weightKg: 0, averageDurationSeconds: null },
    daily: daily.map((day) => ({ ...day, completed: 0, weightKg: 0 })),
  };

  async function openAnalytics(role: SessionUser['role'] = 'MANAGER', result: unknown = snapshot) {
    const view = fixture({ role });

    await screen.findByRole('rowheader', { name: '1234 ABC' });

    view.request.mockResolvedValueOnce(result);

    fireEvent.click(screen.getByRole('button', { name: 'Operational intelligence' }));

    return view;
  }

  it.each(['ADMIN', 'MANAGER', 'DISPATCHER', 'VIEWER'] as const)(
    'loads persisted operational indicators for %s',
    async (role) => {
      const { request } = await openAnalytics(role);

      expect(
        within(await screen.findByRole('article', { name: 'Delivered weight' })).getByText('1.5 t'),
      ).toBeInTheDocument();

      expect(
        within(screen.getByRole('article', { name: 'Average delivery duration' })).getByText(
          '2 min',
        ),
      ).toBeInTheDocument();

      expect(
        within(screen.getByRole('article', { name: 'Fleet utilization' })).getByText('66.67%'),
      ).toBeInTheDocument();

      expect(request).toHaveBeenLastCalledWith('/api/v1/analytics/operations', {
        accessToken: 'synthetic-access-token',
      });

      expect(request).toHaveBeenCalledTimes(2);

      expect(
        screen.getByRole('link', { name: 'Skip to operational intelligence' }),
      ).toHaveAttribute('href', '#analytics-content');
    },
  );

  it('does not expose analytics to a DRIVER account', () => {
    const { request } = fixture({ role: 'DRIVER' });

    expect(
      screen.queryByRole('button', { name: 'Operational intelligence' }),
    ).not.toBeInTheDocument();

    expect(request).not.toHaveBeenCalled();
  });

  it('shows an actual empty period without inventing a duration', async () => {
    await openAnalytics('MANAGER', empty);

    expect(await screen.findByText('No completed deliveries in this period.')).toBeInTheDocument();

    expect(
      within(screen.getByRole('article', { name: 'Completed deliveries' })).getByText('0'),
    ).toBeInTheDocument();

    expect(
      within(screen.getByRole('article', { name: 'Average delivery duration' })).getByText('—'),
    ).toBeInTheDocument();
  });

  it('keeps metrics unknown during loading and ignores a stale response', async () => {
    const view = fixture();
    await screen.findByRole('rowheader', { name: '1234 ABC' });

    const pending = deferred();

    view.request.mockReturnValueOnce(pending.promise);

    fireEvent.click(screen.getByRole('button', { name: 'Operational intelligence' }));

    expect(screen.getByRole('status')).toHaveTextContent('Loading operational indicators');

    expect(screen.queryByRole('article', { name: 'Delivered weight' })).not.toBeInTheDocument();

    expect(screen.getByRole('button', { name: 'Refresh analytics' })).toBeDisabled();

    fireEvent.click(screen.getByRole('link', { name: 'Fleet management' }));

    await act(async () => {
      pending.resolve(snapshot);
    });

    expect(screen.getByRole('rowheader', { name: '1234 ABC' })).toBeInTheDocument();

    expect(
      screen.queryByRole('heading', { name: 'Operational intelligence' }),
    ).not.toBeInTheDocument();
  });

  it('blocks requests when the session is unavailable', async () => {
    const view = fixture();
    await screen.findByRole('rowheader', { name: '1234 ABC' });

    view.store.getAccessToken.mockReturnValue(null);

    fireEvent.click(screen.getByRole('button', { name: 'Operational intelligence' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Session unavailable');

    expect(view.request).toHaveBeenCalledTimes(1);
  });

  it('recovers from a failed request using the renewed token', async () => {
    const view = fixture();
    await screen.findByRole('rowheader', { name: '1234 ABC' });

    view.request.mockRejectedValueOnce(new Error('Offline'));

    fireEvent.click(screen.getByRole('button', { name: 'Operational intelligence' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Unable to load operational indicators',
    );

    view.store.getAccessToken.mockReturnValue('renewed-token');
    view.request.mockResolvedValueOnce(snapshot);

    fireEvent.click(screen.getByRole('button', { name: 'Refresh analytics' }));

    expect(await screen.findByRole('article', { name: 'Delivered weight' })).toBeInTheDocument();

    expect(view.request).toHaveBeenLastCalledWith('/api/v1/analytics/operations', {
      accessToken: 'renewed-token',
    });

    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it.each([
    { name: 'a null response', value: null },
    {
      name: 'negative vehicle totals',
      value: { ...snapshot, fleet: { ...snapshot.fleet, total: -1 } },
    },
    {
      name: 'utilization above 100 percent',
      value: { ...snapshot, fleet: { ...snapshot.fleet, utilizationPercent: 101 } },
    },
    {
      name: 'invalid reporting date',
      value: { ...snapshot, fromDate: '2026-02-30' },
    },
    {
      name: 'incomplete history',
      value: { ...snapshot, daily: daily.slice(1) },
    },
    {
      name: 'inconsistent delivery totals',
      value: { ...snapshot, deliveries: { ...snapshot.deliveries, completed: 2 } },
    },
    {
      name: 'missing duration for completed deliveries',
      value: {
        ...snapshot,
        deliveries: { ...snapshot.deliveries, averageDurationSeconds: null },
      },
    },
  ])('rejects $name', async ({ value }) => {
    await openAnalytics('MANAGER', value);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Unable to load operational indicators',
    );

    expect(screen.queryByRole('article', { name: 'Delivered weight' })).not.toBeInTheDocument();
  });

  it('updates language without repeating the analytics request', async () => {
    const view = await openAnalytics();

    await screen.findByRole('article', { name: 'Delivered weight' });

    view.rerender(<ControlCenter {...view.props} language="pt" />);

    expect(screen.getByRole('heading', { name: 'Inteligência operacional' })).toBeInTheDocument();

    expect(
      within(screen.getByRole('article', { name: 'Peso entregue' })).getByText('1,5 t'),
    ).toBeInTheDocument();

    view.rerender(<ControlCenter {...view.props} language="es" />);

    expect(screen.getByRole('heading', { name: 'Inteligencia operativa' })).toBeInTheDocument();

    expect(view.request).toHaveBeenCalledTimes(2);
  });

  it('formats single-resource totals without pluralization errors', async () => {
    const view = await openAnalytics('MANAGER', {
      ...empty,
      fleet: {
        total: 1,
        nonInactive: 1,
        available: 1,
        allocated: 0,
        utilizationPercent: 0,
      },
      drivers: { total: 1, available: 1, reserved: 0 },
    });

    expect(await screen.findByText('Registered vehicles: 1')).toBeInTheDocument();
    expect(screen.getByText('Registered drivers: 1')).toBeInTheDocument();

    view.rerender(<ControlCenter {...view.props} language="pt" />);

    expect(screen.getByText('Veículos cadastrados: 1')).toBeInTheDocument();
    expect(screen.getByText('Motoristas cadastrados: 1')).toBeInTheDocument();

    view.rerender(<ControlCenter {...view.props} language="es" />);

    expect(screen.getByText('Vehículos registrados: 1')).toBeInTheDocument();
    expect(screen.getByText('Conductores registrados: 1')).toBeInTheDocument();
  });

  it('provides accessible daily delivery records', async () => {
    await openAnalytics();

    await screen.findByRole('article', { name: 'Delivered weight' });

    fireEvent.click(screen.getByText('View daily records'));

    const table = screen.getByRole('table', { name: 'Daily delivery history' });

    expect(within(table).getAllByRole('rowheader')).toHaveLength(30);
    expect(within(table).getAllByRole('columnheader')).toHaveLength(3);
  });
});

describe('cross-module operational consistency', () => {
  const assignment = {
    id: 'dispatch-1',
    reference: 'DSP-001',
    vehicleId: 'vehicle-1',
    driverId: 'driver-1',
    cargoId: 'cargo-1',
    status: 'PLANNED',
    createdAt: '2026-12-14T20:00:00Z',
  };

  const driver = {
    id: 'driver-1',
    employeeCode: 'DRV-001',
    fullName: 'Test Driver',
    licenseCategory: 'CE',
    licenseExpiresOn: '2099-12-31',
    status: 'AVAILABLE',
  };

  const customer = {
    id: 'customer-1',
    customerCode: 'CUS-001',
    companyName: 'Test Customer',
    city: 'Zaragoza',
    countryCode: 'ES',
    status: 'ACTIVE',
  };

  const cargo = {
    id: 'cargo-1',
    reference: 'CRG-001',
    customerId: 'customer-1',
    description: 'Equipment',
    weightKg: 1500,
    originCity: 'Zaragoza',
    originCountry: 'ES',
    destinationCity: 'Lyon',
    destinationCountry: 'FR',
    status: 'READY',
  };

  it('excludes reserved vehicles from availability and blocks manual operations', async () => {
    const view = fixture({
      role: 'MANAGER',
      result: [vehicles[0]],
      dispatches: [assignment],
    });

    const row = (await screen.findByRole('rowheader', { name: '1234 ABC' })).closest('tr')!;

    expect(within(row).getByText('Reserved / DSP-001')).toBeInTheDocument();
    expect(within(row).getByText('Managed in Dispatch Center')).toBeInTheDocument();
    expect(within(row).queryByRole('form', { name: 'Operation' })).not.toBeInTheDocument();

    expect(
      within(screen.getByRole('article', { name: 'Available' })).getByText('0'),
    ).toBeInTheDocument();

    expect(
      within(screen.getByRole('article', { name: 'Unavailable' })).getByText('1'),
    ).toBeInTheDocument();

    expect(view.dispatchRequest).toHaveBeenCalledWith('/api/v1/dispatches', {
      accessToken: 'synthetic-access-token',
    });
  });

  it('shows active reservations consistently across the three resource directories', async () => {
    const view = fixture({
      role: 'MANAGER',
      result: [vehicles[0]],
      dispatches: [assignment],
    });

    await screen.findByText('Reserved / DSP-001');

    view.request.mockResolvedValueOnce([driver]);
    fireEvent.click(screen.getByRole('button', { name: 'Driver management' }));

    const driverRow = (await screen.findByRole('rowheader', { name: 'DRV-001' })).closest('tr')!;

    expect(within(driverRow).getByText('Reserved / DSP-001')).toBeInTheDocument();

    expect(
      within(driverRow).queryByRole('form', { name: 'Update status: DRV-001' }),
    ).not.toBeInTheDocument();

    view.request.mockResolvedValueOnce([customer]).mockResolvedValueOnce([cargo]);

    fireEvent.click(screen.getByRole('button', { name: 'Customers and cargo' }));

    const cargoRow = (await screen.findByRole('rowheader', { name: 'CRG-001' })).closest('tr')!;

    expect(within(cargoRow).getByText('Reserved / DSP-001')).toBeInTheDocument();

    expect(
      within(cargoRow).queryByRole('form', { name: 'Update status: CRG-001' }),
    ).not.toBeInTheDocument();

    expect(view.dispatchRequest).toHaveBeenCalledTimes(3);
  });

  it('reloads the fleet when returning from another module', async () => {
    const view = fixture({
      role: 'MANAGER',
      result: [vehicles[0]],
    });

    await screen.findByRole('rowheader', { name: '1234 ABC' });

    view.request.mockResolvedValueOnce([driver]);

    fireEvent.click(screen.getByRole('button', { name: 'Driver management' }));

    await screen.findByRole('rowheader', { name: 'DRV-001' });

    view.dispatchRequest.mockResolvedValue([assignment]);

    fireEvent.click(screen.getByRole('link', { name: 'Fleet management' }));

    expect(await screen.findByText('Reserved / DSP-001')).toBeInTheDocument();

    expect(view.dispatchRequest).toHaveBeenCalledTimes(3);

    expect(
      within(screen.getByRole('article', { name: 'Available' })).getByText('0'),
    ).toBeInTheDocument();
  });

  it.each(['COMPLETED', 'CANCELLED'])(
    'restores availability after a dispatch becomes %s',
    async (status) => {
      const view = fixture({
        role: 'MANAGER',
        result: [vehicles[0]],
        dispatches: [assignment],
      });

      await screen.findByText('Reserved / DSP-001');

      view.dispatchRequest.mockResolvedValue([{ ...assignment, status }]);

      fireEvent.click(screen.getByRole('button', { name: 'Refresh fleet' }));

      const row = (await screen.findByRole('rowheader', { name: '1234 ABC' })).closest('tr')!;

      expect(within(row).getByRole('form', { name: 'Operation' })).toBeInTheDocument();

      expect(
        within(screen.getByRole('article', { name: 'Available' })).getByText('1'),
      ).toBeInTheDocument();
    },
  );

  it('identifies an in-transit assignment and prevents manual trip completion', async () => {
    fixture({
      role: 'MANAGER',
      result: [{ ...vehicles[0], status: 'IN_TRANSIT' }],
      dispatches: [{ ...assignment, status: 'IN_TRANSIT' }],
    });

    const row = (await screen.findByRole('rowheader', { name: '1234 ABC' })).closest('tr')!;

    expect(within(row).getByText('In transit / DSP-001')).toBeInTheDocument();

    expect(within(row).queryByRole('form', { name: 'Operation' })).not.toBeInTheDocument();

    expect(
      within(screen.getByRole('article', { name: 'In transit' })).getByText('1'),
    ).toBeInTheDocument();
  });

  it('keeps reserved resources read-only for VIEWER', async () => {
    fixture({
      role: 'VIEWER',
      result: [vehicles[0]],
      dispatches: [assignment],
    });

    expect(await screen.findByText('Reserved / DSP-001')).toBeInTheDocument();

    expect(screen.queryByRole('columnheader', { name: 'Actions' })).not.toBeInTheDocument();
  });

  it('does not query reservations for a DRIVER account', () => {
    const view = fixture({ role: 'DRIVER' });

    expect(view.request).not.toHaveBeenCalled();
    expect(view.dispatchRequest).not.toHaveBeenCalled();
  });

  it.each([
    null,
    [null],
    [{ ...assignment, status: 'UNKNOWN' }],
    [{ ...assignment, createdAt: 'invalid' }],
    [assignment, { ...assignment, id: 'dispatch-2', reference: 'DSP-002' }],
  ])('fails closed for malformed or conflicting reservation data %#', async (dispatches) => {
    fixture({ dispatches });

    expect(await screen.findByRole('alert')).toHaveTextContent('Unable to load fleet');

    expect(screen.queryByRole('table')).not.toBeInTheDocument();

    expect(
      within(screen.getByRole('article', { name: 'Available' })).getByText('—'),
    ).toBeInTheDocument();
  });

  it('keeps fleet availability unknown until reservation data arrives', async () => {
    const pending = deferred();

    fixture({ dispatches: pending.promise });

    expect(screen.getByRole('status')).toHaveTextContent('Loading fleet');

    expect(
      within(screen.getByRole('article', { name: 'Available' })).getByText('—'),
    ).toBeInTheDocument();

    await act(async () => {
      pending.resolve([assignment]);
    });

    expect(await screen.findByText('Reserved / DSP-001')).toBeInTheDocument();
  });

  it('distinguishes expired licenses from available drivers', async () => {
    const view = fixture();

    await screen.findByRole('rowheader', { name: '1234 ABC' });

    view.request.mockResolvedValueOnce([{ ...driver, licenseExpiresOn: '2000-01-01' }]);

    fireEvent.click(screen.getByRole('button', { name: 'Driver management' }));

    expect(await screen.findByRole('cell', { name: 'License expired' })).toBeInTheDocument();
  });

  it('reports driver status conflicts without treating them as duplicate employee codes', async () => {
    const view = fixture();

    await screen.findByRole('rowheader', { name: '1234 ABC' });

    view.request.mockResolvedValueOnce([driver]);

    fireEvent.click(screen.getByRole('button', { name: 'Driver management' }));

    await screen.findByRole('rowheader', { name: 'DRV-001' });

    view.request.mockRejectedValueOnce(new ApiError(classifyStatus(409), 409));

    fireEvent.change(screen.getByLabelText('Driver status: DRV-001'), {
      target: { value: 'INACTIVE' },
    });

    fireEvent.submit(screen.getByRole('form', { name: 'Update status: DRV-001' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Resource conflict. Refresh before retrying.',
    );

    expect(
      within(screen.getByRole('form', { name: 'Update status: DRV-001' })).getByRole('button', {
        name: 'Update status',
      }),
    ).toBeDisabled();
  });

  it('translates reservations without reloading the fleet', async () => {
    const view = fixture({ dispatches: [assignment] });

    await screen.findByText('Reserved / DSP-001');

    view.rerender(<ControlCenter {...view.props} language="pt" />);

    expect(screen.getByText('Reservado / DSP-001')).toBeInTheDocument();

    view.rerender(<ControlCenter {...view.props} language="es" />);

    expect(screen.getByText('Reservado / DSP-001')).toBeInTheDocument();

    expect(view.dispatchRequest).toHaveBeenCalledTimes(1);
  });
});

describe('operational navigation presentation', () => {
  it('marks the active module and removes the fleet highlight when leaving it', async () => {
    const view = fixture();

    await screen.findByRole('rowheader', { name: '1234 ABC' });

    const fleet = screen.getByRole('link', { name: 'Fleet management' });
    const drivers = screen.getByRole('button', { name: 'Driver management' });

    expect(fleet).toHaveAttribute('aria-current', 'page');
    expect(drivers).toHaveAttribute('aria-pressed', 'false');

    view.request.mockResolvedValueOnce([]);

    fireEvent.click(drivers);

    await screen.findByText('No drivers registered.');

    expect(fleet).not.toHaveAttribute('aria-current');
    expect(drivers).toHaveAttribute('aria-pressed', 'true');

    fireEvent.click(fleet);

    await screen.findByRole('rowheader', { name: '1234 ABC' });

    expect(fleet).toHaveAttribute('aria-current', 'page');
    expect(drivers).toHaveAttribute('aria-pressed', 'false');
  });
});

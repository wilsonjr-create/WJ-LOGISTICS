import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { HttpClient } from '../../shared/api/httpClient';
import type { ReactiveSession } from '../auth/reactiveSession';
import type { Language } from '../institutional/content';
import { ApiError } from '../../shared/api/ApiError';
import { Button } from '../../shared/components/Button';
import { dispatchCopy, dispatchNavigation } from './dispatchCopy';

const statuses = ['PLANNED', 'IN_TRANSIT', 'COMPLETED', 'CANCELLED'] as const;
type DispatchStatus = (typeof statuses)[number];

interface Dispatch {
  id: string;
  reference: string;
  cargoId: string;
  vehicleId: string;
  driverId: string;
  status: DispatchStatus;
  createdAt: string;
}

interface Customer {
  id: string;
  companyName: string;
  status: string;
}

interface Cargo {
  id: string;
  reference: string;
  customerId: string;
  weightKg: number;
  originCity: string;
  originCountry: string;
  destinationCity: string;
  destinationCountry: string;
  status: string;
}

interface Vehicle {
  id: string;
  licensePlate: string;
  manufacturer: string;
  model: string;
  type: string;
  status: string;
  loadCapacityKg: number;
  mileage: number;
}

interface Driver {
  id: string;
  employeeCode: string;
  fullName: string;
  licenseCategory: string;
  licenseExpiresOn: string;
  status: string;
}

interface Snapshot {
  dispatches: Dispatch[];
  customers: Customer[];
  cargo: Cargo[];
  vehicles: Vehicle[];
  drivers: Driver[];
  today: string;
}

interface Props {
  client: HttpClient;
  store: ReactiveSession;
  language: Language;
  busy: boolean;
  canManage: boolean;
}

type Result =
  { revision: number; data: Snapshot } | { revision: number; error: 'loadError' | 'session' };

type Row = Record<string, unknown>;

const fieldClass = 'w-full rounded-md border border-wj-border bg-wj-background p-3 text-wj-text';

function isRow(value: unknown): value is Row {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function strings(value: Row, keys: string[]) {
  return keys.every((key) => typeof value[key] === 'string');
}

function validNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value >= 0;
}

function isDispatch(value: unknown): value is Dispatch {
  return (
    isRow(value) &&
    strings(value, ['id', 'reference', 'cargoId', 'vehicleId', 'driverId']) &&
    statuses.some((status) => status === value.status) &&
    typeof value.createdAt === 'string' &&
    Number.isFinite(Date.parse(value.createdAt))
  );
}

function isCustomer(value: unknown): value is Customer {
  return (
    isRow(value) &&
    strings(value, ['id', 'companyName']) &&
    ['ACTIVE', 'INACTIVE'].some((status) => status === value.status)
  );
}

function isCargo(value: unknown): value is Cargo {
  return (
    isRow(value) &&
    strings(value, [
      'id',
      'reference',
      'customerId',
      'originCity',
      'originCountry',
      'destinationCity',
      'destinationCountry',
    ]) &&
    validNumber(value.weightKg) &&
    value.weightKg > 0 &&
    ['PENDING', 'READY', 'CANCELLED', 'DELIVERED'].some((status) => status === value.status)
  );
}

function isVehicle(value: unknown): value is Vehicle {
  return (
    isRow(value) &&
    strings(value, ['id', 'licensePlate', 'manufacturer', 'model', 'type', 'status']) &&
    validNumber(value.loadCapacityKg) &&
    validNumber(value.mileage) &&
    Number.isSafeInteger(value.mileage)
  );
}

function isDriver(value: unknown): value is Driver {
  return (
    isRow(value) &&
    strings(value, ['id', 'employeeCode', 'fullName', 'licenseCategory', 'status']) &&
    typeof value.licenseExpiresOn === 'string' &&
    /^\d{4}-\d{2}-\d{2}$/.test(value.licenseExpiresOn)
  );
}

function readList<T>(value: unknown, guard: (item: unknown) => item is T): T[] {
  if (!Array.isArray(value) || !value.every(guard)) {
    throw new Error('Invalid dispatch response');
  }

  return value;
}

function businessDay() {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Madrid',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date());

  const part = (type: string) => parts.find((value) => value.type === type)?.value ?? '';
  return `${part('year')}-${part('month')}-${part('day')}`;
}

export function DispatchCenter({ client, store, language, busy, canManage }: Props) {
  const text = dispatchCopy[language];

  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState<Result | null>(null);
  const [cargoId, setCargoId] = useState('');
  const [pending, setPending] = useState(false);

  const [error, setError] = useState<'invalid' | 'session' | 'conflict' | 'failed' | null>(null);

  const lock = useRef(false);

  const current = result?.revision === revision ? result : null;
  const data = current && 'data' in current ? current.data : null;
  const blocked = busy || pending || error === 'conflict' || error === 'failed';

  useEffect(() => {
    let active = true;

    async function load() {
      try {
        const accessToken = store.getAccessToken();

        if (!accessToken) {
          if (active) setResult({ revision, error: 'session' });
          return;
        }

        const [dispatches, customers, cargo, vehicles, drivers] = await Promise.all([
          client.request('/api/v1/dispatches', { accessToken }),
          client.request('/api/v1/customers', { accessToken }),
          client.request('/api/v1/cargo', { accessToken }),
          client.request('/api/v1/vehicles', { accessToken }),
          client.request('/api/v1/drivers', { accessToken }),
        ]);

        const snapshot = {
          dispatches: readList(dispatches, isDispatch),
          customers: readList(customers, isCustomer),
          cargo: readList(cargo, isCargo),
          vehicles: readList(vehicles, isVehicle),
          drivers: readList(drivers, isDriver),
          today: businessDay(),
        };

        if (active) setResult({ revision, data: snapshot });
      } catch {
        if (active) setResult({ revision, error: 'loadError' });
      }
    }

    void load();
    return () => {
      active = false;
    };
  }, [client, store, revision]);

  const activeDispatches =
    data?.dispatches.filter(
      (dispatch) => dispatch.status === 'PLANNED' || dispatch.status === 'IN_TRANSIT',
    ) ?? [];

  const reservedCargo = new Set(activeDispatches.map((dispatch) => dispatch.cargoId));
  const reservedVehicles = new Set(activeDispatches.map((dispatch) => dispatch.vehicleId));
  const reservedDrivers = new Set(activeDispatches.map((dispatch) => dispatch.driverId));

  const eligibleCargo =
    data?.cargo.filter(
      (cargo) =>
        cargo.status === 'READY' &&
        !reservedCargo.has(cargo.id) &&
        data.customers.some(
          (customer) => customer.id === cargo.customerId && customer.status === 'ACTIVE',
        ),
    ) ?? [];

  const selectedCargo = eligibleCargo.find((cargo) => cargo.id === cargoId);

  const eligibleVehicles =
    data?.vehicles.filter(
      (vehicle) =>
        selectedCargo !== undefined &&
        vehicle.type === 'TRUCK' &&
        vehicle.status === 'AVAILABLE' &&
        !reservedVehicles.has(vehicle.id) &&
        vehicle.loadCapacityKg >= selectedCargo.weightKg,
    ) ?? [];

  const eligibleDrivers =
    data?.drivers.filter(
      (driver) =>
        driver.status === 'AVAILABLE' &&
        driver.licenseCategory === 'CE' &&
        driver.licenseExpiresOn >= data.today &&
        !reservedDrivers.has(driver.id),
    ) ?? [];

  function refresh() {
    setError(null);
    setCargoId('');
    setRevision((value) => value + 1);
  }

  async function mutate(path: string, method: 'POST' | 'PATCH', body?: object) {
    if (!data || !canManage || blocked || lock.current) return;

    const accessToken = store.getAccessToken();

    if (!accessToken) {
      setError('session');
      return;
    }

    lock.current = true;
    setPending(true);
    setError(null);

    try {
      await client.request(path, {
        method,
        accessToken,
        ...(body === undefined ? {} : { body }),
      });

      refresh();
    } catch (failure) {
      setError(failure instanceof ApiError && failure.status === 409 ? 'conflict' : 'failed');
    } finally {
      lock.current = false;
      setPending(false);
    }
  }

  function plan(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canManage || blocked || lock.current) return;

    const form = new FormData(event.currentTarget);
    const read = (name: string) => String(form.get(name) ?? '').trim();

    const body = {
      reference: read('reference').toUpperCase(),
      cargoId: read('cargoId'),
      vehicleId: read('vehicleId'),
      driverId: read('driverId'),
    };

    if (
      !/^[A-Z0-9][A-Z0-9-]{0,39}$/.test(body.reference) ||
      body.cargoId !== selectedCargo?.id ||
      !eligibleVehicles.some((vehicle) => vehicle.id === body.vehicleId) ||
      !eligibleDrivers.some((driver) => driver.id === body.driverId)
    ) {
      setError('invalid');
      return;
    }

    void mutate('/api/v1/dispatches', 'POST', body);
  }

  function action(dispatch: Dispatch, operation: string, body?: object) {
    return mutate(
      `/api/v1/dispatches/${encodeURIComponent(dispatch.id)}/${operation}`,
      'PATCH',
      body,
    );
  }

  const locale = language === 'pt' ? 'pt-BR' : language === 'es' ? 'es-ES' : 'en-GB';

  return (
    <section id="dispatch-content" tabIndex={-1} className="mt-8 grid gap-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h2 className="text-xl font-semibold">{dispatchNavigation[language]}</h2>
        <Button
          variant="secondary"
          disabled={busy || pending || current === null}
          onClick={refresh}
        >
          {text.refresh}
        </Button>
      </div>

      {!current && <p role="status">{text.loading}</p>}

      {current && 'error' in current && (
        <p role="alert" className="text-wj-critical">
          {text[current.error]}
        </p>
      )}

      {error && (
        <p role="alert" className="text-wj-critical">
          {text[error]}
        </p>
      )}

      {data && (
        <>
          <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
            {statuses.map((status) => (
              <div key={status} className="rounded-lg border border-wj-border bg-wj-panel p-5">
                <p className="text-sm text-wj-muted">{text.states[status]}</p>
                <p className="mt-3 text-3xl font-semibold">
                  {data.dispatches.filter((dispatch) => dispatch.status === status).length}
                </p>
              </div>
            ))}
          </div>

          {canManage && (
            <form
              aria-label={text.plan}
              onSubmit={plan}
              className="rounded-lg border border-wj-border bg-wj-panel p-6"
            >
              <h3 className="mb-2 text-lg font-semibold">{text.plan}</h3>
              <p className="mb-5 text-sm text-wj-muted">{text.pilot}</p>

              {(eligibleCargo.length === 0 || eligibleDrivers.length === 0) && (
                <p className="mb-4 text-sm text-wj-muted">{text.unavailable}</p>
              )}

              <fieldset disabled={blocked} className="grid gap-4 md:grid-cols-2">
                <label className="grid gap-2 text-sm">
                  {text.reference}
                  <input name="reference" required maxLength={40} className={fieldClass} />
                </label>

                <label className="grid gap-2 text-sm">
                  {text.cargo}
                  <select
                    name="cargoId"
                    value={cargoId}
                    onChange={(event) => setCargoId(event.target.value)}
                    required
                    className={fieldClass}
                  >
                    <option value="">{text.choose}</option>
                    {eligibleCargo.map((cargo) => (
                      <option key={cargo.id} value={cargo.id}>
                        {cargo.reference} - {cargo.originCity} / {cargo.destinationCity}
                        {' - '}
                        {cargo.weightKg.toLocaleString(locale)} kg
                      </option>
                    ))}
                  </select>
                </label>

                <label className="grid gap-2 text-sm">
                  {text.vehicle}
                  <select
                    key={cargoId}
                    name="vehicleId"
                    disabled={!selectedCargo}
                    required
                    defaultValue=""
                    className={fieldClass}
                  >
                    <option value="">{text.choose}</option>
                    {eligibleVehicles.map((vehicle) => (
                      <option key={vehicle.id} value={vehicle.id}>
                        {vehicle.licensePlate} - {vehicle.manufacturer} {vehicle.model}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="grid gap-2 text-sm">
                  {text.driver}
                  <select name="driverId" required defaultValue="" className={fieldClass}>
                    <option value="">{text.choose}</option>
                    {eligibleDrivers.map((driver) => (
                      <option key={driver.id} value={driver.id}>
                        {driver.employeeCode} - {driver.fullName}
                      </option>
                    ))}
                  </select>
                </label>

                {selectedCargo && eligibleVehicles.length === 0 && (
                  <p className="text-sm text-wj-muted">{text.unavailable}</p>
                )}

                <div>
                  <Button
                    type="submit"
                    loading={pending}
                    disabled={
                      !selectedCargo ||
                      eligibleVehicles.length === 0 ||
                      eligibleDrivers.length === 0
                    }
                  >
                    {text.plan}
                  </Button>
                </div>
              </fieldset>
            </form>
          )}

          <div className="overflow-x-auto rounded-lg border border-wj-border bg-wj-panel">
            {data.dispatches.length === 0 ? (
              <p className="p-8 text-wj-muted">{text.empty}</p>
            ) : (
              <table className="w-full min-w-[1080px] text-left text-sm">
                <caption className="sr-only">{dispatchNavigation[language]}</caption>
                <thead className="bg-wj-surface text-xs uppercase text-wj-muted">
                  <tr>
                    {[
                      text.reference,
                      text.cargo,
                      text.customer,
                      text.route,
                      text.vehicle,
                      text.driver,
                      text.created,
                      text.status,
                    ].map((label) => (
                      <th key={label} scope="col" className="p-4">
                        {label}
                      </th>
                    ))}
                    {canManage && (
                      <th scope="col" className="p-4">
                        {text.actions}
                      </th>
                    )}
                  </tr>
                </thead>

                <tbody>
                  {data.dispatches.map((dispatch) => {
                    const cargo = data.cargo.find((value) => value.id === dispatch.cargoId);
                    const vehicle = data.vehicles.find((value) => value.id === dispatch.vehicleId);
                    const driver = data.drivers.find((value) => value.id === dispatch.driverId);
                    const customer = data.customers.find((value) => value.id === cargo?.customerId);

                    return (
                      <tr key={dispatch.id} className="border-t border-wj-border">
                        <th scope="row" className="p-4">
                          {dispatch.reference}
                        </th>

                        <td className="p-4">
                          {cargo?.reference ?? dispatch.cargoId}
                          {cargo && (
                            <p className="mt-1 text-xs text-wj-muted">
                              {cargo.weightKg.toLocaleString(locale)} kg
                            </p>
                          )}
                        </td>

                        <td className="p-4">{customer?.companyName ?? '—'}</td>

                        <td className="p-4">
                          {cargo
                            ? `${cargo.originCity}, ${cargo.originCountry} → ${cargo.destinationCity}, ${cargo.destinationCountry}`
                            : '—'}
                        </td>

                        <td className="p-4">
                          {vehicle?.licensePlate ?? dispatch.vehicleId}
                          {vehicle && (
                            <p className="mt-1 text-xs text-wj-muted">
                              {vehicle.manufacturer} {vehicle.model}
                            </p>
                          )}
                        </td>

                        <td className="p-4">{driver?.fullName ?? dispatch.driverId}</td>

                        <td className="p-4">
                          {new Intl.DateTimeFormat(locale, {
                            dateStyle: 'short',
                            timeStyle: 'short',
                            timeZone: 'Europe/Madrid',
                          }).format(new Date(dispatch.createdAt))}
                        </td>

                        <td className="p-4">
                          <span className="rounded-md border border-wj-border px-2 py-1">
                            {text.states[dispatch.status]}
                          </span>
                        </td>

                        {canManage && (
                          <td className="p-4">
                            {dispatch.status === 'PLANNED' && (
                              <div className="grid min-w-40 gap-2">
                                <Button
                                  disabled={blocked}
                                  onClick={() => void action(dispatch, 'start')}
                                >
                                  {text.start}
                                </Button>

                                <Button
                                  disabled={blocked}
                                  variant="secondary"
                                  onClick={() => void action(dispatch, 'cancel')}
                                >
                                  {text.cancel}
                                </Button>
                              </div>
                            )}

                            {dispatch.status === 'IN_TRANSIT' && vehicle && (
                              <form
                                aria-label={`${text.complete}: ${dispatch.reference}`}
                                onSubmit={(event) => {
                                  event.preventDefault();
                                  if (blocked || lock.current) return;

                                  const raw = String(
                                    new FormData(event.currentTarget).get('mileage') ?? '',
                                  );

                                  const mileage = Number(raw);

                                  if (
                                    !raw.trim() ||
                                    !Number.isSafeInteger(mileage) ||
                                    mileage < vehicle.mileage
                                  ) {
                                    setError('invalid');
                                    return;
                                  }

                                  void action(dispatch, 'complete', { mileage });
                                }}
                              >
                                <fieldset disabled={blocked} className="grid min-w-44 gap-2">
                                  <label className="grid gap-2 text-xs">
                                    {text.mileage}
                                    <input
                                      name="mileage"
                                      type="number"
                                      min={vehicle.mileage}
                                      max={Number.MAX_SAFE_INTEGER}
                                      step={1}
                                      required
                                      defaultValue={vehicle.mileage}
                                      className={fieldClass}
                                    />
                                  </label>

                                  <Button type="submit">{text.complete}</Button>
                                </fieldset>
                              </form>
                            )}
                          </td>
                        )}
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            )}
          </div>
        </>
      )}
    </section>
  );
}

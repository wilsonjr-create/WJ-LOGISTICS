import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { HttpClient } from '../../shared/api/httpClient';
import type { ReactiveSession } from '../auth/reactiveSession';
import type { Language } from '../institutional/content';
import { ApiError } from '../../shared/api/ApiError';
import { Button } from '../../shared/components/Button';
import { OperationalStatus } from './OperationalStatus';
import { commerceCopy, commerceNavigation } from './commerceCopy';
import { fetchReservations, reservationCopy, reservationLabel } from './reservations';
import type { ReservationIndex } from './reservations';

const customerStates = ['ACTIVE', 'INACTIVE'] as const;
const cargoEditableStates = ['PENDING', 'READY', 'CANCELLED'] as const;
const cargoStates = [...cargoEditableStates, 'DELIVERED'] as const;

type CustomerStatus = (typeof customerStates)[number];
type CargoStatus = (typeof cargoStates)[number];
type Status = CustomerStatus | CargoStatus;
type Copy = (typeof commerceCopy)[Language];

interface Customer {
  id: string;
  customerCode: string;
  companyName: string;
  city: string;
  countryCode: string;
  status: CustomerStatus;
}

interface Cargo {
  id: string;
  reference: string;
  customerId: string;
  description: string;
  weightKg: number;
  originCity: string;
  originCountry: string;
  destinationCity: string;
  destinationCountry: string;
  status: CargoStatus;
}

interface Props {
  client: HttpClient;
  store: ReactiveSession;
  language: Language;
  busy: boolean;
  canManage: boolean;
}

type Result =
  | { revision: number; customers: Customer[]; cargo: Cargo[]; reservations: ReservationIndex }
  | { revision: number; error: 'loadError' | 'session' };

const fieldClass = 'w-full rounded-md border border-wj-border bg-wj-background p-3 text-wj-text';

const sectionClass = 'overflow-hidden rounded-lg border border-wj-border bg-wj-panel';

function validText(value: string, maximum: number) {
  return value.length > 0 && value.length <= maximum;
}

function country(value: string) {
  return /^[A-Z]{2}$/.test(value);
}

function isCustomer(value: unknown): value is Customer {
  if (!value || typeof value !== 'object') return false;
  const v = value as Partial<Customer>;

  return (
    typeof v.id === 'string' &&
    typeof v.customerCode === 'string' &&
    typeof v.companyName === 'string' &&
    typeof v.city === 'string' &&
    typeof v.countryCode === 'string' &&
    customerStates.some((state) => state === v.status)
  );
}

function isCargo(value: unknown): value is Cargo {
  if (!value || typeof value !== 'object') return false;
  const v = value as Partial<Cargo>;

  return (
    typeof v.id === 'string' &&
    typeof v.reference === 'string' &&
    typeof v.customerId === 'string' &&
    typeof v.description === 'string' &&
    typeof v.weightKg === 'number' &&
    Number.isFinite(v.weightKg) &&
    v.weightKg > 0 &&
    typeof v.originCity === 'string' &&
    typeof v.originCountry === 'string' &&
    typeof v.destinationCity === 'string' &&
    typeof v.destinationCountry === 'string' &&
    cargoStates.some((state) => state === v.status)
  );
}

function TextField({ name, label, maxLength }: { name: string; label: string; maxLength: number }) {
  return (
    <label className="grid gap-2 text-sm">
      {label}
      <input name={name} required maxLength={maxLength} className={fieldClass} />
    </label>
  );
}

function StatusEditor({
  code,
  status,
  options,
  text,
  disabled,
  onUpdate,
}: {
  code: string;
  status: Status;
  options: readonly Status[];
  text: Copy;
  disabled: boolean;
  onUpdate: (status: Status) => void;
}) {
  return (
    <form
      aria-label={`${text.update}: ${code}`}
      onSubmit={(event) => {
        event.preventDefault();
        if (disabled) return;

        const selected = new FormData(event.currentTarget).get('status');
        const next = options.find((value) => value === selected);
        if (next) onUpdate(next);
      }}
    >
      <fieldset disabled={disabled} className="grid min-w-44 gap-2">
        <select
          name="status"
          aria-label={`${text.status}: ${code}`}
          defaultValue={status}
          className={fieldClass}
        >
          {options.map((value) => (
            <option key={value} value={value}>
              {text.states[value]}
            </option>
          ))}
        </select>
        <Button type="submit" variant="secondary">
          {text.update}
        </Button>
      </fieldset>
    </form>
  );
}

export function CustomerCargoManagement({ client, store, language, busy, canManage }: Props) {
  const text = commerceCopy[language];
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState<Result | null>(null);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<'invalid' | 'session' | 'conflict' | 'failed' | null>(null);

  const lock = useRef(false);
  const current = result?.revision === revision ? result : null;
  const data = current && 'customers' in current ? current : null;
  const activeCustomers = data?.customers.filter((customer) => customer.status === 'ACTIVE') ?? [];
  const blocked = busy || pending || error === 'failed' || error === 'conflict';

  useEffect(() => {
    let active = true;

    async function load() {
      try {
        const accessToken = store.getAccessToken();

        if (!accessToken) {
          if (active) setResult({ revision, error: 'session' });
          return;
        }

        const [customers, cargo, reservations] = await Promise.all([
          client.request('/api/v1/customers', { accessToken }),
          client.request('/api/v1/cargo', { accessToken }),
          fetchReservations(client, accessToken),
        ]);

        if (
          !Array.isArray(customers) ||
          !customers.every(isCustomer) ||
          !Array.isArray(cargo) ||
          !cargo.every(isCargo)
        ) {
          throw new Error('Invalid operational response');
        }

        if (active) setResult({ revision, customers, cargo, reservations });
      } catch {
        if (active) setResult({ revision, error: 'loadError' });
      }
    }

    void load();
    return () => {
      active = false;
    };
  }, [client, store, revision]);

  function refresh() {
    setError(null);
    setRevision((value) => value + 1);
  }

  async function mutate(path: string, method: 'POST' | 'PATCH', body: object) {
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
      await client.request(path, { method, accessToken, body });
      refresh();
    } catch (failure) {
      setError(failure instanceof ApiError && failure.status === 409 ? 'conflict' : 'failed');
    } finally {
      lock.current = false;
      setPending(false);
    }
  }

  function registerCustomer(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canManage || blocked || lock.current) return;

    const form = new FormData(event.currentTarget);
    const read = (name: string) => String(form.get(name) ?? '').trim();

    const body = {
      customerCode: read('customerCode').toUpperCase(),
      companyName: read('companyName'),
      city: read('city'),
      countryCode: read('countryCode').toUpperCase(),
    };

    if (
      !/^[A-Z0-9][A-Z0-9-]{0,29}$/.test(body.customerCode) ||
      !validText(body.companyName, 150) ||
      !validText(body.city, 100) ||
      !country(body.countryCode)
    ) {
      setError('invalid');
      return;
    }

    void mutate('/api/v1/customers', 'POST', body);
  }

  function registerCargo(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canManage || blocked || lock.current) return;

    const form = new FormData(event.currentTarget);
    const read = (name: string) => String(form.get(name) ?? '').trim();
    const weight = read('weightKg');

    const body = {
      reference: read('reference').toUpperCase(),
      customerId: read('customerId'),
      description: read('description'),
      weightKg: Number(weight),
      originCity: read('originCity'),
      originCountry: read('originCountry').toUpperCase(),
      destinationCity: read('destinationCity'),
      destinationCountry: read('destinationCountry').toUpperCase(),
    };

    if (
      !/^[A-Z0-9][A-Z0-9-]{0,39}$/.test(body.reference) ||
      !activeCustomers.some((customer) => customer.id === body.customerId) ||
      !validText(body.description, 300) ||
      !/^\d{1,9}(?:\.\d{1,3})?$/.test(weight) ||
      body.weightKg <= 0 ||
      !validText(body.originCity, 100) ||
      !validText(body.destinationCity, 100) ||
      !country(body.originCountry) ||
      !country(body.destinationCountry)
    ) {
      setError('invalid');
      return;
    }

    void mutate('/api/v1/cargo', 'POST', body);
  }

  return (
    <section id="commerce-content" tabIndex={-1} className="mt-8 grid gap-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h2 className="text-xl font-semibold">{commerceNavigation[language]}</h2>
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
          <section className={sectionClass} aria-label={text.customers}>
            <h3 className="border-b border-wj-border p-6 text-lg font-semibold">
              {text.customers} ({data.customers.length})
            </h3>

            {canManage && (
              <form
                aria-label={text.registerCustomer}
                onSubmit={registerCustomer}
                className="border-b border-wj-border p-6"
              >
                <h4 className="mb-4 font-semibold">{text.registerCustomer}</h4>
                <fieldset disabled={blocked} className="grid gap-4 md:grid-cols-2">
                  <TextField name="customerCode" label={text.customerCode} maxLength={30} />
                  <TextField name="companyName" label={text.companyName} maxLength={150} />
                  <TextField name="city" label={text.city} maxLength={100} />
                  <TextField name="countryCode" label={text.countryCode} maxLength={2} />
                  <div>
                    <Button type="submit" loading={pending}>
                      {text.addCustomer}
                    </Button>
                  </div>
                </fieldset>
              </form>
            )}

            {data.customers.length === 0 ? (
              <p className="p-6 text-wj-muted">{text.customerEmpty}</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[700px] text-left text-sm">
                  <caption className="sr-only">{text.customers}</caption>
                  <thead className="bg-wj-surface text-xs uppercase text-wj-muted">
                    <tr>
                      {[
                        text.customerCode,
                        text.companyName,
                        text.city,
                        text.countryCode,
                        text.status,
                      ].map((label) => (
                        <th key={label} scope="col" className="p-4">
                          {label}
                        </th>
                      ))}
                      {canManage && (
                        <th scope="col" className="p-4">
                          {text.update}
                        </th>
                      )}
                    </tr>
                  </thead>

                  <tbody>
                    {data.customers.map((customer) => (
                      <tr key={customer.id} className="border-t border-wj-border">
                        <th scope="row" className="p-4">
                          {customer.customerCode}
                        </th>
                        <td className="p-4">{customer.companyName}</td>
                        <td className="p-4">{customer.city}</td>
                        <td className="p-4">{customer.countryCode}</td>
                        <td className="p-4">
                          <OperationalStatus status={customer.status}>
                            {text.states[customer.status]}
                          </OperationalStatus>
                        </td>

                        {canManage && (
                          <td className="p-4">
                            <StatusEditor
                              code={customer.customerCode}
                              status={customer.status}
                              options={customerStates}
                              text={text}
                              disabled={blocked}
                              onUpdate={(status) =>
                                void mutate(
                                  `/api/v1/customers/${encodeURIComponent(customer.id)}/status`,
                                  'PATCH',
                                  { status },
                                )
                              }
                            />
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <section className={sectionClass} aria-label={text.cargo}>
            <h3 className="border-b border-wj-border p-6 text-lg font-semibold">
              {text.cargo} ({data.cargo.length})
            </h3>

            {canManage && (
              <form
                aria-label={text.registerCargo}
                onSubmit={registerCargo}
                className="border-b border-wj-border p-6"
              >
                <h4 className="mb-4 font-semibold">{text.registerCargo}</h4>

                {activeCustomers.length === 0 && (
                  <p className="mb-4 text-sm text-wj-muted">{text.noActive}</p>
                )}

                <fieldset
                  disabled={blocked || activeCustomers.length === 0}
                  className="grid gap-4 md:grid-cols-2 xl:grid-cols-3"
                >
                  <TextField name="reference" label={text.reference} maxLength={40} />

                  <label className="grid gap-2 text-sm">
                    {text.customer}
                    <select name="customerId" required defaultValue="" className={fieldClass}>
                      <option value="">{text.choose}</option>
                      {activeCustomers.map((customer) => (
                        <option key={customer.id} value={customer.id}>
                          {customer.customerCode} - {customer.companyName}
                        </option>
                      ))}
                    </select>
                  </label>

                  <label className="grid gap-2 text-sm">
                    {text.weightKg}
                    <input
                      name="weightKg"
                      type="number"
                      min="0.001"
                      max="999999999.999"
                      step="0.001"
                      required
                      className={fieldClass}
                    />
                  </label>

                  <TextField name="description" label={text.description} maxLength={300} />
                  <TextField name="originCity" label={text.originCity} maxLength={100} />
                  <TextField name="originCountry" label={text.originCountry} maxLength={2} />
                  <TextField name="destinationCity" label={text.destinationCity} maxLength={100} />
                  <TextField
                    name="destinationCountry"
                    label={text.destinationCountry}
                    maxLength={2}
                  />

                  <div className="flex items-end">
                    <Button type="submit" loading={pending}>
                      {text.addCargo}
                    </Button>
                  </div>
                </fieldset>
              </form>
            )}

            {data.cargo.length === 0 ? (
              <p className="p-6 text-wj-muted">{text.cargoEmpty}</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[1000px] text-left text-sm">
                  <caption className="sr-only">{text.cargo}</caption>
                  <thead className="bg-wj-surface text-xs uppercase text-wj-muted">
                    <tr>
                      {[
                        text.reference,
                        text.customer,
                        text.description,
                        text.weightKg,
                        text.originCity,
                        text.destinationCity,
                        text.status,
                      ].map((label) => (
                        <th key={label} scope="col" className="p-4">
                          {label}
                        </th>
                      ))}
                      {canManage && (
                        <th scope="col" className="p-4">
                          {text.update}
                        </th>
                      )}
                    </tr>
                  </thead>

                  <tbody>
                    {data.cargo.map((cargo) => (
                      <tr key={cargo.id} className="border-t border-wj-border">
                        <th scope="row" className="p-4">
                          {cargo.reference}
                        </th>
                        <td className="p-4">
                          {data.customers.find((customer) => customer.id === cargo.customerId)
                            ?.companyName ?? cargo.customerId}
                        </td>
                        <td className="p-4">{cargo.description}</td>
                        <td className="p-4 whitespace-nowrap">
                          {cargo.weightKg.toLocaleString(
                            language === 'pt' ? 'pt-BR' : language === 'es' ? 'es-ES' : 'en-GB',
                          )}{' '}
                          kg
                        </td>
                        <td className="p-4">
                          {cargo.originCity}, {cargo.originCountry}
                        </td>
                        <td className="p-4">
                          {cargo.destinationCity}, {cargo.destinationCountry}
                        </td>
                        <td className="p-4">
                          <OperationalStatus
                            status={data.reservations.cargo.get(cargo.id)?.status ?? cargo.status}
                          >
                            {reservationLabel(
                              language,
                              data.reservations.cargo.get(cargo.id),
                              text.states[cargo.status],
                            )}
                          </OperationalStatus>
                        </td>

                        {canManage && (
                          <td className="p-4">
                            {data.reservations.cargo.has(cargo.id) ? (
                              <span className="text-xs text-wj-muted">
                                {reservationCopy[language].managed}
                              </span>
                            ) : (
                              cargo.status !== 'CANCELLED' &&
                              cargo.status !== 'DELIVERED' && (
                                <StatusEditor
                                  code={cargo.reference}
                                  status={cargo.status}
                                  options={cargoEditableStates}
                                  text={text}
                                  disabled={blocked}
                                  onUpdate={(status) =>
                                    void mutate(
                                      `/api/v1/cargo/${encodeURIComponent(cargo.id)}/status`,
                                      'PATCH',
                                      { status },
                                    )
                                  }
                                />
                              )
                            )}
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </section>
  );
}

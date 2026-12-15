import { driverNavigation } from './driverCopy';
import { businessDay, fetchReservations, reservationCopy, reservationLabel } from './reservations';
import type { ReservationIndex } from './reservations';
import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { HttpClient } from '../../shared/api/httpClient';
import type { ReactiveSession } from '../auth/reactiveSession';
import type { Language } from '../institutional/content';
import { ApiError } from '../../shared/api/ApiError';
import { Button } from '../../shared/components/Button';
import { OperationalStatus } from './OperationalStatus';

const categories = ['B', 'C1', 'C1E', 'C', 'CE'] as const;
const statuses = ['AVAILABLE', 'UNAVAILABLE', 'INACTIVE'] as const;

type DriverStatus = (typeof statuses)[number];

interface Driver {
  id: string;
  employeeCode: string;
  fullName: string;
  licenseCategory: (typeof categories)[number];
  licenseExpiresOn: string;
  status: DriverStatus;
}

const copy = {
  en: {
    register: 'Register driver',
    code: 'Employee code',
    name: 'Full name',
    category: 'License category',
    expiry: 'License expiration',
    status: 'Driver status',
    save: 'Add driver',
    apply: 'Update status',
    refresh: 'Refresh drivers',
    loading: 'Loading drivers...',
    empty: 'No drivers registered.',
    error: 'Unable to load drivers.',
    session: 'Session unavailable. Sign in again.',
    invalid: 'Check the driver information.',
    duplicate: 'Employee code already registered.',
    failed: 'Operation not confirmed. Refresh before retrying.',
    states: {
      AVAILABLE: 'Available',
      UNAVAILABLE: 'Unavailable',
      INACTIVE: 'Inactive',
    },
  },
  pt: {
    register: 'Cadastrar motorista',
    code: 'Código do funcionário',
    name: 'Nome completo',
    category: 'Categoria da habilitação',
    expiry: 'Validade da habilitação',
    status: 'Situação do motorista',
    save: 'Adicionar motorista',
    apply: 'Atualizar situação',
    refresh: 'Atualizar motoristas',
    loading: 'Carregando motoristas...',
    empty: 'Nenhum motorista cadastrado.',
    error: 'Não foi possível carregar os motoristas.',
    session: 'Sessão indisponível. Entre novamente.',
    invalid: 'Verifique os dados do motorista.',
    duplicate: 'Código de funcionário já cadastrado.',
    failed: 'Operação não confirmada. Atualize antes de tentar novamente.',
    states: {
      AVAILABLE: 'Disponível',
      UNAVAILABLE: 'Indisponível',
      INACTIVE: 'Inativo',
    },
  },
  es: {
    register: 'Registrar conductor',
    code: 'Código de empleado',
    name: 'Nombre completo',
    category: 'Categoría del permiso',
    expiry: 'Caducidad del permiso',
    status: 'Estado del conductor',
    save: 'Añadir conductor',
    apply: 'Actualizar estado',
    refresh: 'Actualizar conductores',
    loading: 'Cargando conductores...',
    empty: 'No hay conductores registrados.',
    error: 'No se pudieron cargar los conductores.',
    session: 'Sesión no disponible. Inicia sesión de nuevo.',
    invalid: 'Comprueba los datos del conductor.',
    duplicate: 'Código de empleado ya registrado.',
    failed: 'Operación no confirmada. Actualiza antes de reintentar.',
    states: {
      AVAILABLE: 'Disponible',
      UNAVAILABLE: 'No disponible',
      INACTIVE: 'Inactivo',
    },
  },
};

function isDriver(value: unknown): value is Driver {
  if (!value || typeof value !== 'object') return false;
  const driver = value as Partial<Driver>;

  return (
    typeof driver.id === 'string' &&
    driver.id.length > 0 &&
    typeof driver.employeeCode === 'string' &&
    typeof driver.fullName === 'string' &&
    typeof driver.licenseExpiresOn === 'string' &&
    /^\d{4}-\d{2}-\d{2}$/.test(driver.licenseExpiresOn) &&
    categories.some((category) => category === driver.licenseCategory) &&
    statuses.some((status) => status === driver.status)
  );
}

type Result =
  | { revision: number; drivers: Driver[]; reservations: ReservationIndex }
  | { revision: number; error: 'error' | 'session' };

interface Props {
  client: HttpClient;
  store: ReactiveSession;
  language: Language;
  busy: boolean;
  canManage: boolean;
}

export function DriverManagement({ client, store, language, busy, canManage }: Props) {
  const text = copy[language];
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState<Result | null>(null);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<
    'invalid' | 'session' | 'duplicate' | 'conflict' | 'failed' | null
  >(null);
  const lock = useRef(false);

  const current = result?.revision === revision ? result : null;
  const data = current && 'drivers' in current ? current : null;
  const drivers = data?.drivers ?? null;
  const reservations = data?.reservations.drivers;
  const today = businessDay();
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

        const [response, reservations] = await Promise.all([
          client.request('/api/v1/drivers', { accessToken }),
          fetchReservations(client, accessToken),
        ]);

        if (!Array.isArray(response) || !response.every(isDriver)) {
          throw new Error('Invalid driver response');
        }

        if (active) setResult({ revision, drivers: response, reservations });
      } catch {
        if (active) setResult({ revision, error: 'error' });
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
      if (failure instanceof ApiError && failure.status === 409) {
        setError(method === 'POST' ? 'duplicate' : 'conflict');
      } else {
        setError('failed');
      }
    } finally {
      lock.current = false;
      setPending(false);
    }
  }

  function register(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    const data = new FormData(event.currentTarget);
    const read = (name: string) => String(data.get(name) ?? '').trim();

    const body = {
      employeeCode: read('employeeCode').toUpperCase(),
      fullName: read('fullName'),
      licenseCategory: read('licenseCategory'),
      licenseExpiresOn: read('licenseExpiresOn'),
    };

    if (
      !/^[A-Z0-9][A-Z0-9-]{0,29}$/.test(body.employeeCode) ||
      !body.fullName ||
      !/^\d{4}-\d{2}-\d{2}$/.test(body.licenseExpiresOn) ||
      !categories.some((category) => category === body.licenseCategory)
    ) {
      setError('invalid');
      return;
    }

    void mutate('/api/v1/drivers', 'POST', body);
  }

  const fieldClass = 'w-full rounded-md border border-wj-border bg-wj-background p-3 text-wj-text';

  return (
    <section
      id="drivers-content"
      tabIndex={-1}
      aria-labelledby="drivers-heading"
      className="mt-8 overflow-hidden rounded-lg border border-wj-border bg-wj-panel"
    >
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-wj-border p-6">
        <h2 id="drivers-heading" className="text-xl font-semibold">
          {driverNavigation[language]}
        </h2>
        <Button
          variant="secondary"
          disabled={busy || pending || current === null}
          onClick={refresh}
        >
          {text.refresh}
        </Button>
      </div>

      {current === null && (
        <p role="status" className="p-6 text-wj-muted">
          {text.loading}
        </p>
      )}
      {current && 'error' in current && (
        <p role="alert" className="p-6 text-wj-critical">
          {text[current.error]}
        </p>
      )}

      {drivers !== null && (
        <>
          {canManage && (
            <form
              aria-label={text.register}
              onSubmit={register}
              className="border-b border-wj-border p-6"
            >
              <h3 className="mb-4 font-semibold">{text.register}</h3>

              <fieldset disabled={blocked} className="grid gap-4 md:grid-cols-2">
                <label className="grid gap-2 text-sm">
                  {text.code}
                  <input name="employeeCode" required maxLength={30} className={fieldClass} />
                </label>

                <label className="grid gap-2 text-sm">
                  {text.name}
                  <input name="fullName" required maxLength={150} className={fieldClass} />
                </label>

                <label className="grid gap-2 text-sm">
                  {text.category}
                  <select name="licenseCategory" className={fieldClass}>
                    {categories.map((category) => (
                      <option key={category} value={category}>
                        {category}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="grid gap-2 text-sm">
                  {text.expiry}
                  <input name="licenseExpiresOn" type="date" required className={fieldClass} />
                </label>

                <div>
                  <Button type="submit" loading={pending}>
                    {text.save}
                  </Button>
                </div>
              </fieldset>
            </form>
          )}

          {error && (
            <p role="alert" className="p-5 text-wj-critical">
              {error === 'conflict' ? reservationCopy[language].conflict : text[error]}
            </p>
          )}

          {drivers.length === 0 ? (
            <p role="status" className="p-8 text-wj-muted">
              {text.empty}
            </p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[680px] text-left text-sm">
                <caption className="sr-only">{driverNavigation[language]}</caption>
                <thead className="bg-wj-surface text-xs uppercase text-wj-muted">
                  <tr>
                    {[text.code, text.name, text.category, text.expiry, text.status].map(
                      (label) => (
                        <th key={label} scope="col" className="p-5">
                          {label}
                        </th>
                      ),
                    )}
                    {canManage && (
                      <th scope="col" className="p-5">
                        {text.apply}
                      </th>
                    )}
                  </tr>
                </thead>
                <tbody>
                  {drivers.map((driver) => (
                    <tr key={driver.id} className="border-t border-wj-border">
                      <th scope="row" className="p-5">
                        {driver.employeeCode}
                      </th>
                      <td className="p-5">{driver.fullName}</td>
                      <td className="p-5">{driver.licenseCategory}</td>
                      <td className="p-5 whitespace-nowrap">{driver.licenseExpiresOn}</td>
                      <td className="p-5">
                        <OperationalStatus
                          status={
                            reservations?.get(driver.id)?.status ??
                            (driver.status === 'AVAILABLE' && driver.licenseExpiresOn < today
                              ? 'EXPIRED'
                              : driver.status)
                          }
                        >
                          {reservationLabel(
                            language,
                            reservations?.get(driver.id),
                            driver.status === 'AVAILABLE' && driver.licenseExpiresOn < today
                              ? reservationCopy[language].expired
                              : text.states[driver.status],
                          )}
                        </OperationalStatus>
                      </td>

                      {canManage && (
                        <td className="p-5">
                          {reservations?.has(driver.id) ? (
                            <span className="text-xs text-wj-muted">
                              {reservationCopy[language].managed}
                            </span>
                          ) : (
                            <form
                              aria-label={`${text.apply}: ${driver.employeeCode}`}
                              onSubmit={(event) => {
                                event.preventDefault();
                                const status = new FormData(event.currentTarget).get('status');
                                if (statuses.some((value) => value === status)) {
                                  void mutate(
                                    `/api/v1/drivers/${encodeURIComponent(driver.id)}/status`,
                                    'PATCH',
                                    { status },
                                  );
                                }
                              }}
                            >
                              <fieldset disabled={blocked} className="grid gap-2">
                                <select
                                  name="status"
                                  aria-label={`${text.status}: ${driver.employeeCode}`}
                                  defaultValue={driver.status}
                                  className={fieldClass}
                                >
                                  {statuses.map((status) => (
                                    <option key={status} value={status}>
                                      {text.states[status]}
                                    </option>
                                  ))}
                                </select>
                                <Button variant="secondary" type="submit">
                                  {text.apply}
                                </Button>
                              </fieldset>
                            </form>
                          )}
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </>
      )}
    </section>
  );
}

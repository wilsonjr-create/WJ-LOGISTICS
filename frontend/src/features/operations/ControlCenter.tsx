import { VehicleRegistration } from './VehicleRegistration';
import { VehicleActions } from './VehicleActions';
import { fetchReservations, reservationCopy, reservationLabel } from './reservations';
import type { ReservationIndex } from './reservations';
import { DriverManagement } from './DriverManagement';
import { driverNavigation } from './driverCopy';
import { commerceNavigation } from './commerceCopy';
import { DispatchCenter } from './DispatchCenter';
import { dispatchNavigation } from './dispatchCopy';
import { OperationalAnalytics } from './OperationalAnalytics';
import { analyticsCopy, analyticsNavigation } from './analyticsCopy';
import { CustomerCargoManagement } from './CustomerCargoManagement';
import { useEffect, useState } from 'react';
import type { HttpClient } from '../../shared/api/httpClient';
import { BrandMark } from '../../shared/components/BrandMark';
import { Button } from '../../shared/components/Button';
import { OperationalStatus } from './OperationalStatus';
import type { ReactiveSession } from '../auth/reactiveSession';
import type { SessionUser } from '../auth/sessionManager';
import type { Language } from '../institutional/content';

const statuses = [
  'AVAILABLE',
  'IN_TRANSIT',
  'IN_MAINTENANCE',
  'OUT_OF_SERVICE',
  'INACTIVE',
] as const;
type VehicleStatus = (typeof statuses)[number];

interface Vehicle {
  id: string;
  licensePlate: string;
  manufacturer: string;
  model: string;
  mileage: number;
  status: VehicleStatus;
}

type FleetResponse =
  | { key: string; status: 'ready'; vehicles: Vehicle[]; reservations: ReservationIndex }
  | { key: string; status: 'error'; reason: 'fleet' | 'session' };

const copy = {
  en: {
    title: 'Operations Control Center',
    subtitle: 'Fleet, drivers, cargo and operational intelligence.',
    overview: 'Fleet overview',
    fleet: 'Fleet management',
    total: 'Total vehicles',
    available: 'Available',
    transit: 'In transit',
    unavailable: 'Unavailable',
    plate: 'License plate',
    vehicle: 'Vehicle',
    mileage: 'Mileage',
    status: 'Status',
    refresh: 'Refresh fleet',
    logout: 'Sign out',
    language: 'Language',
    navigation: 'Operations navigation',
    skip: 'Skip to fleet',
    loading: 'Loading fleet...',
    empty: 'No vehicles registered.',
    error: 'Unable to load fleet. Please try again.',
    expired: 'Session unavailable. Sign out and sign in again.',
    restricted: 'Your role does not have access to fleet records.',
    session: 'Authenticated session',
    states: {
      AVAILABLE: 'Available',
      IN_TRANSIT: 'In transit',
      IN_MAINTENANCE: 'Maintenance',
      OUT_OF_SERVICE: 'Out of service',
      INACTIVE: 'Inactive',
    },
  },
  pt: {
    title: 'Central de Operações',
    subtitle: 'Frota, motoristas, cargas e inteligência operacional.',
    overview: 'Visão geral da frota',
    fleet: 'Gestão de frota',
    total: 'Total de veículos',
    available: 'Disponíveis',
    transit: 'Em viagem',
    unavailable: 'Indisponíveis',
    plate: 'Placa',
    vehicle: 'Veículo',
    mileage: 'Quilometragem',
    status: 'Situação',
    refresh: 'Atualizar frota',
    logout: 'Sair',
    language: 'Idioma',
    navigation: 'Navegação de operações',
    skip: 'Ir para a frota',
    loading: 'Carregando frota...',
    empty: 'Nenhum veículo cadastrado.',
    error: 'Não foi possível carregar a frota. Tente novamente.',
    expired: 'Sessão indisponível. Saia e entre novamente.',
    restricted: 'Seu perfil não tem acesso aos registros da frota.',
    session: 'Sessão autenticada',
    states: {
      AVAILABLE: 'Disponível',
      IN_TRANSIT: 'Em viagem',
      IN_MAINTENANCE: 'Em manutenção',
      OUT_OF_SERVICE: 'Fora de serviço',
      INACTIVE: 'Inativo',
    },
  },
  es: {
    title: 'Centro de Operaciones',
    subtitle: 'Flota, conductores, cargas e inteligencia operativa.',
    overview: 'Resumen de la flota',
    fleet: 'Gestión de flotas',
    total: 'Total de vehículos',
    available: 'Disponibles',
    transit: 'En viaje',
    unavailable: 'No disponibles',
    plate: 'Matrícula',
    vehicle: 'Vehículo',
    mileage: 'Kilometraje',
    status: 'Estado',
    refresh: 'Actualizar flota',
    logout: 'Cerrar sesión',
    language: 'Idioma',
    navigation: 'Navegación de operaciones',
    skip: 'Ir a la flota',
    loading: 'Cargando flota...',
    empty: 'No hay vehículos registrados.',
    error: 'No se pudo cargar la flota. Inténtalo de nuevo.',
    expired: 'Sesión no disponible. Cierra sesión y vuelve a entrar.',
    restricted: 'Tu perfil no tiene acceso a los registros de la flota.',
    session: 'Sesión autenticada',
    states: {
      AVAILABLE: 'Disponible',
      IN_TRANSIT: 'En viaje',
      IN_MAINTENANCE: 'En mantenimiento',
      OUT_OF_SERVICE: 'Fuera de servicio',
      INACTIVE: 'Inactivo',
    },
  },
} satisfies Record<
  Language,
  {
    title: string;
    subtitle: string;
    overview: string;
    fleet: string;
    total: string;
    available: string;
    transit: string;
    unavailable: string;
    plate: string;
    vehicle: string;
    mileage: string;
    status: string;
    refresh: string;
    logout: string;
    language: string;
    navigation: string;
    skip: string;
    loading: string;
    empty: string;
    error: string;
    expired: string;
    restricted: string;
    session: string;
    states: Record<VehicleStatus, string>;
  }
>;

function isVehicle(value: unknown): value is Vehicle {
  if (typeof value !== 'object' || value === null) return false;
  const vehicle = value as Partial<Vehicle>;
  return (
    typeof vehicle.id === 'string' &&
    vehicle.id.length > 0 &&
    typeof vehicle.licensePlate === 'string' &&
    typeof vehicle.manufacturer === 'string' &&
    typeof vehicle.model === 'string' &&
    typeof vehicle.mileage === 'number' &&
    Number.isSafeInteger(vehicle.mileage) &&
    vehicle.mileage >= 0 &&
    statuses.some((status) => status === vehicle.status)
  );
}

interface ControlCenterProps {
  store: ReactiveSession;
  client: HttpClient;
  user: SessionUser;
  language: Language;
  busy: boolean;
  onLanguage: (language: Language) => void;
  onLogout: () => void;
}

export function ControlCenter({
  store,
  client,
  user,
  language,
  busy,
  onLanguage,
  onLogout,
}: ControlCenterProps) {
  const text = copy[language];
  const canManage = ['ADMIN', 'MANAGER'].includes(user.role);
  const actionsTitle = { en: 'Actions', pt: 'Ações', es: 'Acciones' }[language];
  const canRead = ['ADMIN', 'MANAGER', 'DISPATCHER', 'VIEWER'].includes(user.role);
  const [revision, setRevision] = useState(0);
  const [activeModule, setActiveModule] = useState<
    'fleet' | 'drivers' | 'commerce' | 'dispatch' | 'analytics'
  >('fleet');
  const [response, setResponse] = useState<FleetResponse | null>(null);
  const requestKey = `${user.userId}:${user.role}:${revision}`;
  const current = response?.key === requestKey ? response : null;
  const loading = current === null;

  useEffect(() => {
    if (!canRead || activeModule !== 'fleet') return;
    let active = true;

    async function load() {
      try {
        const accessToken = store.getAccessToken();
        if (!accessToken) {
          if (active) setResponse({ key: requestKey, status: 'error', reason: 'session' });
          return;
        }
        const [result, reservations] = await Promise.all([
          client.request('/api/v1/vehicles', { accessToken }),
          fetchReservations(client, accessToken),
        ]);
        if (!Array.isArray(result) || !result.every(isVehicle))
          throw new Error('Invalid fleet response');
        if (active)
          setResponse({
            key: requestKey,
            status: 'ready',
            vehicles: result,
            reservations,
          });
      } catch {
        if (active) setResponse({ key: requestKey, status: 'error', reason: 'fleet' });
      }
    }

    void load();
    return () => {
      active = false;
    };
  }, [activeModule, canRead, client, requestKey, store]);

  const vehicles = current?.status === 'ready' ? current.vehicles : [];
  const reservations = current?.status === 'ready' ? current.reservations.vehicles : undefined;

  const available = vehicles.filter(
    (vehicle) => vehicle.status === 'AVAILABLE' && !reservations?.has(vehicle.id),
  ).length;

  const transit = vehicles.filter(
    (vehicle) =>
      vehicle.status === 'IN_TRANSIT' || reservations?.get(vehicle.id)?.status === 'IN_TRANSIT',
  ).length;

  function showFleet() {
    if (activeModule !== 'fleet') {
      setRevision((value) => value + 1);
      setActiveModule('fleet');
    }
  }
  const metrics = [
    { label: text.total, value: vehicles.length },
    { label: text.available, value: available },
    { label: text.transit, value: transit },
    { label: text.unavailable, value: vehicles.length - available - transit },
  ];

  return (
    <div className="min-h-screen bg-wj-background text-wj-text lg:grid lg:grid-cols-[256px_minmax(0,1fr)]">
      <a
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:bg-wj-panel focus:p-4"
        href={
          canRead && activeModule === 'analytics'
            ? '#analytics-content'
            : canRead && activeModule === 'dispatch'
              ? '#dispatch-content'
              : canRead && activeModule === 'commerce'
                ? '#commerce-content'
                : canRead && activeModule === 'drivers'
                  ? '#drivers-content'
                  : '#fleet-content'
        }
      >
        {canRead && activeModule === 'analytics'
          ? analyticsCopy[language].skip
          : canRead && activeModule === 'dispatch'
            ? dispatchNavigation[language]
            : canRead && activeModule === 'commerce'
              ? commerceNavigation[language]
              : canRead && activeModule === 'drivers'
                ? driverNavigation[language]
                : text.skip}
      </a>
      <aside className="border-b border-wj-border bg-wj-panel p-6 lg:sticky lg:top-0 lg:h-screen lg:self-start lg:overflow-y-auto lg:border-r lg:border-b-0">
        <a href="/#home" aria-label="WJ Logistics">
          <BrandMark variant="lockup" />
        </a>
        <p className="mt-8 text-xs font-semibold tracking-[0.2em] text-wj-muted">
          {{ en: 'CONTROL CENTER', pt: 'CENTRAL DE CONTROLE', es: 'CENTRO DE CONTROL' }[language]}
        </p>
        <nav
          className="mt-4 flex flex-wrap gap-2 lg:flex-col lg:flex-nowrap"
          aria-label={text.navigation}
        >
          {canRead && (
            <a
              href="#fleet-overview"
              onClick={showFleet}
              className="rounded-wj-control border border-transparent px-4 py-3 text-sm text-wj-muted hover:bg-wj-elevated hover:text-wj-text"
            >
              {text.overview}
            </a>
          )}
          <a
            href="#fleet-content"
            onClick={showFleet}
            aria-current={activeModule === 'fleet' ? 'page' : undefined}
            className="rounded-wj-control border border-transparent px-4 py-3 text-sm font-medium text-wj-muted hover:bg-wj-elevated hover:text-wj-text aria-[current=page]:border-wj-border-strong aria-[current=page]:bg-wj-elevated aria-[current=page]:text-wj-text"
          >
            {text.fleet}
          </a>
          {canRead && (
            <button
              type="button"
              disabled={busy}
              aria-pressed={activeModule === 'drivers'}
              onClick={() => setActiveModule('drivers')}
              className="rounded-wj-control border border-transparent px-4 py-3 text-left text-sm font-medium text-wj-muted hover:bg-wj-elevated aria-pressed:border-wj-border-strong aria-pressed:bg-wj-elevated aria-pressed:text-wj-text"
            >
              {driverNavigation[language]}
            </button>
          )}
          {canRead && (
            <button
              type="button"
              disabled={busy}
              aria-pressed={activeModule === 'commerce'}
              onClick={() => setActiveModule('commerce')}
              className="rounded-wj-control border border-transparent px-4 py-3 text-left text-sm font-medium text-wj-muted hover:bg-wj-elevated aria-pressed:border-wj-border-strong aria-pressed:bg-wj-elevated aria-pressed:text-wj-text"
            >
              {commerceNavigation[language]}
            </button>
          )}
          {canRead && (
            <button
              type="button"
              disabled={busy}
              aria-pressed={activeModule === 'dispatch'}
              onClick={() => setActiveModule('dispatch')}
              className="rounded-wj-control border border-transparent px-4 py-3 text-left text-sm font-medium text-wj-muted hover:bg-wj-elevated aria-pressed:border-wj-border-strong aria-pressed:bg-wj-elevated aria-pressed:text-wj-text"
            >
              {dispatchNavigation[language]}
            </button>
          )}
          {canRead && (
            <button
              type="button"
              disabled={busy}
              aria-pressed={activeModule === 'analytics'}
              onClick={() => setActiveModule('analytics')}
              className="rounded-wj-control border border-transparent px-4 py-3 text-left text-sm font-medium text-wj-muted hover:bg-wj-elevated aria-pressed:border-wj-border-strong aria-pressed:bg-wj-elevated aria-pressed:text-wj-text"
            >
              {analyticsNavigation[language]}
            </button>
          )}
        </nav>
      </aside>
      <main className="min-w-0 p-5 sm:p-8 lg:p-10">
        <header className="flex flex-wrap items-start justify-between gap-6 border-b border-wj-border pb-7">
          <div>
            <p className="text-xs font-medium tracking-wider text-wj-steel">{text.session}</p>
            <h1 className="mt-2 text-2xl font-semibold tracking-tight sm:text-3xl">{text.title}</h1>
            <p className="mt-2 text-sm text-wj-muted">{text.subtitle}</p>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            <div className="mr-2 text-sm">
              <p className="font-medium">{user.fullName}</p>
              <p className="mt-1 text-xs text-wj-muted">{user.role}</p>
            </div>
            <div className="flex gap-1" role="group" aria-label={text.language}>
              {(['en', 'pt', 'es'] as const).map((value) => (
                <Button
                  variant="ghost"
                  key={value}
                  lang={value}
                  className="px-3 aria-pressed:bg-wj-elevated"
                  aria-pressed={language === value}
                  onClick={() => onLanguage(value)}
                >
                  {value.toUpperCase()}
                </Button>
              ))}
            </div>
            <Button variant="secondary" disabled={busy} onClick={onLogout}>
              {text.logout}
            </Button>
          </div>
        </header>

        {!canRead ? (
          <p
            id="fleet-content"
            tabIndex={-1}
            role="status"
            className="mt-8 rounded-lg border border-wj-border bg-wj-panel p-6"
          >
            {text.restricted}
          </p>
        ) : activeModule === 'analytics' ? (
          <OperationalAnalytics
            key={`${user.userId}:${user.role}`}
            client={client}
            store={store}
            language={language}
            busy={busy}
          />
        ) : activeModule === 'dispatch' ? (
          <DispatchCenter
            key={`${user.userId}:${user.role}`}
            client={client}
            store={store}
            language={language}
            busy={busy}
            canManage={canManage}
          />
        ) : activeModule === 'commerce' ? (
          <CustomerCargoManagement
            key={`${user.userId}:${user.role}`}
            client={client}
            store={store}
            language={language}
            busy={busy}
            canManage={canManage}
          />
        ) : activeModule === 'drivers' ? (
          <DriverManagement
            key={`${user.userId}:${user.role}`}
            client={client}
            store={store}
            language={language}
            busy={busy}
            canManage={canManage}
          />
        ) : (
          <>
            <section
              id="fleet-overview"
              aria-label={text.overview}
              className="mt-8 grid gap-4 sm:grid-cols-2 xl:grid-cols-4"
            >
              {metrics.map(({ label, value }) => (
                <article
                  key={label}
                  aria-label={label}
                  className="rounded-wj-panel border border-wj-border bg-wj-panel p-5 shadow-wj-panel"
                >
                  <p className="text-sm text-wj-muted">{label}</p>
                  <p className="mt-3 text-3xl font-semibold tabular-nums">
                    {current?.status === 'ready' ? value.toLocaleString(language) : '—'}
                  </p>
                </article>
              ))}
            </section>
            <section
              id="fleet-content"
              tabIndex={-1}
              aria-labelledby="fleet-heading"
              aria-busy={loading}
              className="mt-7 overflow-hidden rounded-lg border border-wj-border bg-wj-panel"
            >
              <div className="flex flex-wrap items-center justify-between gap-4 border-b border-wj-border p-5">
                <h2 id="fleet-heading" className="text-lg font-semibold">
                  {text.fleet}
                </h2>
                <Button
                  variant="secondary"
                  disabled={busy || loading}
                  onClick={() => setRevision((value) => value + 1)}
                >
                  {text.refresh}
                </Button>
              </div>
              {current?.status === 'ready' && ['ADMIN', 'MANAGER'].includes(user.role) && (
                <VehicleRegistration
                  key={user.userId}
                  client={client}
                  store={store}
                  language={language}
                  busy={busy}
                  onCreated={() => setRevision((value) => value + 1)}
                />
              )}
              {loading && (
                <p role="status" className="p-8 text-wj-muted">
                  {text.loading}
                </p>
              )}
              {current?.status === 'error' && (
                <p role="alert" className="p-8 text-wj-critical">
                  {current.reason === 'session' ? text.expired : text.error}
                </p>
              )}
              {current?.status === 'ready' && vehicles.length === 0 && (
                <p role="status" className="p-8 text-wj-muted">
                  {text.empty}
                </p>
              )}
              {current?.status === 'ready' && vehicles.length > 0 && (
                <div className="overflow-x-auto">
                  <table className="w-full min-w-[580px] text-left text-sm">
                    <caption className="sr-only">{text.fleet}</caption>
                    <thead className="bg-wj-surface text-xs uppercase tracking-wide text-wj-muted">
                      <tr>
                        <th scope="col" className="px-5 py-4">
                          {text.plate}
                        </th>
                        <th scope="col" className="px-5 py-4">
                          {text.vehicle}
                        </th>
                        <th scope="col" className="px-5 py-4 text-right">
                          {text.mileage}
                        </th>
                        <th scope="col" className="px-5 py-4">
                          {text.status}
                        </th>
                        {canManage && (
                          <th scope="col" className="px-5 py-4">
                            {actionsTitle}
                          </th>
                        )}
                      </tr>
                    </thead>
                    <tbody>
                      {vehicles.map((vehicle) => (
                        <tr
                          key={vehicle.id}
                          className="border-t border-wj-border hover:bg-wj-surface"
                        >
                          <th scope="row" className="px-5 py-5 font-semibold">
                            {vehicle.licensePlate}
                          </th>
                          <td className="px-5 py-5">
                            {vehicle.manufacturer} {vehicle.model}
                          </td>
                          <td className="whitespace-nowrap px-5 py-5 text-right tabular-nums">
                            {vehicle.mileage.toLocaleString(language)} km
                          </td>
                          <td className="px-5 py-5">
                            <OperationalStatus
                              status={reservations?.get(vehicle.id)?.status ?? vehicle.status}
                            >
                              {reservationLabel(
                                language,
                                reservations?.get(vehicle.id),
                                text.states[vehicle.status],
                              )}
                            </OperationalStatus>
                          </td>
                          {canManage && (
                            <td className="px-5 py-4">
                              {reservations?.has(vehicle.id) ? (
                                <span className="text-xs text-wj-muted">
                                  {reservationCopy[language].managed}
                                </span>
                              ) : (
                                <VehicleActions
                                  key={`${vehicle.id}:${vehicle.status}:${vehicle.mileage}`}
                                  vehicle={vehicle}
                                  client={client}
                                  store={store}
                                  language={language}
                                  busy={busy}
                                  onUpdated={() => setRevision((value) => value + 1)}
                                />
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
      </main>
    </div>
  );
}

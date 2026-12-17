import { useContext, useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import type { Language } from '../institutional/content';
import { EnterpriseNavigationContext } from './enterpriseNavigation';
import type { EnterpriseNavigation, EnterprisePage } from './enterpriseNavigation';
import { FleetSimulationContext } from './fleetSimulationContext';
import type { FleetSimulation, FleetVehicle } from './fleetSimulationContext';
import { DemoFleetMap } from './DemoFleetMap';
import { EnterpriseIcon } from './EnterpriseIcon';
import { enterpriseCopy } from './enterpriseCopy';
import { EnterpriseDistanceCharts } from './EnterpriseDistanceCharts';
import { downloadOperationsCsv, operationsCsv } from './operationsCsv';
import { enterpriseLocale, madridTimeZone } from './enterpriseLocale';
import {
  estimatedMinutes,
  fleetMetrics,
  remainingKm,
  selectVehicles,
  simulatedVehicleCode,
  upcoming,
} from './enterpriseMetrics';
import type { FilterStatus, FleetSort } from './enterpriseMetrics';

import { assignmentFor, readRegistry, persistRegistry } from './demoRegistry';
import type { DemoRegistry } from './demoRegistry';
import { registryCopy } from './registryCopy';
import { DriverSpotlight, DriverAnalysis, EnterpriseRegistryPage } from './EnterpriseRegistry';
import { SpainWeatherTile } from './SpainWeatherTile';
import { EnterpriseMedia } from './EnterpriseMedia';
import { DriverTrackingCard } from './DriverTrackingCard';
import { EnterpriseHistory } from './EnterpriseHistory';
import { v8Copy } from './enterpriseV8Copy';
import { departureFor } from './operationalLog';
import { waypointProgress } from './enterpriseV8';

type Copy = (typeof enterpriseCopy)[Language];
const statuses = ['PLANNED', 'IN_TRANSIT', 'DELIVERED'] as const;

function statusLabel(status: FleetVehicle['status'], text: Copy) {
  return status === 'PLANNED'
    ? text.planned
    : status === 'IN_TRANSIT'
      ? text.transit
      : text.delivered;
}

function Badge({ status, text }: { status: FleetVehicle['status']; text: Copy }) {
  return (
    <span className="wj-e-status" data-status={status}>
      {statusLabel(status, text)}
    </span>
  );
}
function Progress({ vehicle, text }: { vehicle: FleetVehicle; text: Copy }) {
  return (
    <span className="wj-e-progress" data-status={vehicle.status}>
      <progress
        value={vehicle.progress}
        max={1}
        aria-label={vehicle.reference + ' · ' + text.progress}
      />
      <span>{Math.floor(vehicle.progress * 100)}%</span>
    </span>
  );
}

function formatDuration(minutes: number | null) {
  return minutes === null
    ? '—'
    : minutes >= 60
      ? Math.floor(minutes / 60) + ' h ' + (minutes % 60) + ' min'
      : minutes + ' min';
}

function Kpis({
  vehicles,
  text,
  onFilter,
  extras,
}: {
  vehicles: FleetVehicle[];
  text: Copy;
  onFilter: (status: FilterStatus) => void;
  extras?: ReactNode;
}) {
  const { total, counts } = fleetMetrics(vehicles);
  const rows = [
    { label: text.total, n: total, detail: text.totalDetail, status: 'ALL', icon: 'deliveries' },
    {
      label: text.transit,
      n: counts.IN_TRANSIT,
      detail: text.transitDetail,
      status: 'IN_TRANSIT',
      icon: 'fleet',
    },
    {
      label: text.planned,
      n: counts.PLANNED,
      detail: text.plannedDetail,
      status: 'PLANNED',
      icon: 'calendar',
    },
    {
      label: text.delivered,
      n: counts.DELIVERED,
      detail: text.deliveredDetail,
      status: 'DELIVERED',
      icon: 'done',
    },
  ] as const;
  return (
    <div className="wj-e-kpis" data-expanded={Boolean(extras)}>
      {rows.map((row) => (
        <button
          key={row.status}
          type="button"
          className="wj-e-kpi"
          data-status={row.status}
          onClick={() => onFilter(row.status)}
        >
          <span className="wj-e-kpi-icon">
            <EnterpriseIcon name={row.icon} />
          </span>
          <span className="wj-e-kpi-content">
            <span className="wj-e-kpi-name">{row.label}</span>
            <strong>{row.n}</strong>
            <small>{row.detail}</small>
            <span className="wj-e-kpi-meter" aria-hidden="true">
              <i style={{ width: (total ? (row.n / total) * 100 : 0) + '%' }} />
            </span>
          </span>
        </button>
      ))}
      {extras}
    </div>
  );
}

function Performance({
  vehicles,
  text,
  language,
}: {
  vehicles: FleetVehicle[];
  text: Copy;
  language: Language;
}) {
  const { counts, total, completion, traveledKm, remainingKm: remaining } = fleetMetrics(vehicles);
  const number = new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 });
  return (
    <section className="wj-e-panel wj-e-performance">
      <h2>{text.performance}</h2>
      <div className="wj-e-performance-body">
        <div
          className="wj-e-completion-ring"
          style={{
            background:
              'conic-gradient(var(--e-ring-color, #16815b) ' +
              completion * 100 +
              '%, var(--e-ring-track, #e3e9f0) 0)',
          }}
        >
          <div>
            <strong>{Math.round(completion * 100)}%</strong>
            <small>{text.completion}</small>
          </div>
        </div>
        <dl className="wj-e-performance-status">
          {statuses.map((status) => (
            <div key={status}>
              <dt>
                <i data-status={status} />
                {statusLabel(status, text)}
              </dt>
              <dd>
                {counts[status]} <small>/ {total}</small>
              </dd>
            </div>
          ))}
        </dl>
      </div>
      <dl className="wj-e-network-metrics">
        <div>
          <dt>{text.traveled}</dt>
          <dd>
            {number.format(traveledKm)} <small>km</small>
          </dd>
        </div>
        <div>
          <dt>{text.distanceRemaining}</dt>
          <dd>
            {number.format(remaining)} <small>km</small>
          </dd>
        </div>
      </dl>
    </section>
  );
}

function NextArrivals({
  vehicles,
  text,
  select,
  dispatch,
  openDeliveries,
}: {
  vehicles: FleetVehicle[];
  text: Copy;
  select: (id: string) => void;
  dispatch: (id: string) => void;
  openDeliveries: () => void;
}) {
  const arrivals = upcoming(vehicles);
  const planned = vehicles.filter((vehicle) => vehicle.status === 'PLANNED');
  return (
    <section className="wj-e-panel wj-e-next">
      <div className="wj-e-next-head">
        <h2>
          {text.next} <small>({arrivals.length})</small>
        </h2>
        <button type="button" className="wj-e-link" onClick={openDeliveries}>
          {text.openDeliveries}
          <EnterpriseIcon name="arrow" />
        </button>
      </div>
      {!arrivals.length && (
        <p className="wj-e-empty">
          {vehicles.length > 0 && vehicles.every((vehicle) => vehicle.status === 'DELIVERED')
            ? text.allComplete
            : text.noArrival}
        </p>
      )}
      <div>
        {arrivals.map((vehicle) => (
          <button
            type="button"
            className="wj-e-arrival"
            key={vehicle.id}
            onClick={() => select(vehicle.id)}
          >
            <span className="wj-e-arrival-icon">
              <EnterpriseIcon name="fleet" />
            </span>
            <span>
              <strong>
                {vehicle.origin} → {vehicle.destination}
              </strong>
              <small>{vehicle.reference}</small>
              <Progress vehicle={vehicle} text={text} />
            </span>
            <span className="wj-e-eta">
              {formatDuration(estimatedMinutes(vehicle))}
              <small>{Math.ceil(remainingKm(vehicle))} km</small>
            </span>
          </button>
        ))}
      </div>
      <div className="wj-e-dispatch-queue">
        <h3>
          {text.dispatchQueue} <span>({planned.length})</span>
        </h3>
        {!planned.length && <p className="wj-e-empty">{text.noPlanned}</p>}
        {planned.map((vehicle) => (
          <div key={vehicle.id} className="wj-e-queue-row">
            <span className="wj-e-arrival-icon">
              <EnterpriseIcon name="route" />
            </span>
            <button type="button" className="wj-e-queue-route" onClick={() => select(vehicle.id)}>
              <strong>
                {vehicle.origin} → {vehicle.destination}
              </strong>
              <small>{vehicle.reference}</small>
            </button>
            <button type="button" className="wj-e-primary" onClick={() => dispatch(vehicle.id)}>
              {text.dispatch}
            </button>
          </div>
        ))}
      </div>
    </section>
  );
}

function RouteMonitor({
  vehicles,
  text,
  language,
  select,
  openTracking,
}: {
  vehicles: FleetVehicle[];
  text: Copy;
  language: Language;
  select: (id: string) => void;
  openTracking: () => void;
}) {
  const { totalKm, traveledKm } = fleetMetrics(vehicles);
  const completion = totalKm > 0 ? Math.min(1, Math.max(0, traveledKm / totalKm)) : 0;
  const number = new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 });
  const ordered = [...vehicles].sort((a, b) => {
    const priority = { IN_TRANSIT: 0, PLANNED: 1, DELIVERED: 2 };
    return (
      priority[a.status] - priority[b.status] ||
      a.destination.localeCompare(b.destination, enterpriseLocale(language))
    );
  });
  return (
    <section className="wj-e-panel wj-e-route-monitor" aria-label={text.routeMonitor}>
      <div className="wj-e-monitor-head">
        <h2>{text.routeMonitor}</h2>
        <button
          className="wj-e-link"
          type="button"
          onClick={openTracking}
          aria-label={text.allTracking}
          title={text.allTracking}
        >
          <EnterpriseIcon name="arrow" />
        </button>
      </div>
      <div className="wj-e-monitor-total">
        <div>
          <small>{text.networkProgress}</small>
          <strong>
            {number.format(traveledKm)} <span>/ {number.format(totalKm)} km</span>
          </strong>
        </div>
        <strong>{Math.round(completion * 100)}%</strong>
      </div>
      <progress
        className="wj-e-network-progress"
        max={1}
        value={completion}
        aria-label={text.networkProgress}
      />
      <div className="wj-e-monitor-routes">
        {ordered.map((vehicle) => (
          <button
            key={vehicle.id}
            type="button"
            className="wj-e-monitor-route"
            data-route-status={vehicle.status}
            aria-label={
              vehicle.destination +
              ' · ' +
              vehicle.reference +
              ' · ' +
              statusLabel(vehicle.status, text)
            }
            onClick={() => select(vehicle.id)}
          >
            <i aria-hidden="true" />
            <span className="wj-e-monitor-name">
              <strong>{vehicle.destination}</strong>
              <small>
                {number.format(vehicle.road.distanceKm)} km · {statusLabel(vehicle.status, text)}
              </small>
            </span>
            <Progress vehicle={vehicle} text={text} />
          </button>
        ))}
        {!vehicles.length && <p className="wj-e-empty">{text.noRows}</p>}
      </div>
    </section>
  );
}

function Activity({
  vehicles,
  completed,
  text,
  language,
  paused,
  select,
}: {
  vehicles: FleetVehicle[];
  completed: ReadonlyMap<string, string | null>;
  text: Copy;
  language: Language;
  paused: boolean;
  select: (id: string) => void;
}) {
  const sorted = [...vehicles].sort(
    (a, b) =>
      (Date.parse(completed.get(b.id) ?? '') || 0) - (Date.parse(completed.get(a.id) ?? '') || 0) ||
      a.reference.localeCompare(b.reference),
  );
  return (
    <section className="wj-e-panel wj-e-activity">
      <h2>{text.activity}</h2>
      <ul>
        {sorted.map((vehicle) => {
          const arrival = completed.get(vehicle.id);
          return (
            <li key={vehicle.id}>
              <button type="button" onClick={() => select(vehicle.id)}>
                <i data-status={vehicle.status} />
                <span>
                  <strong>{vehicle.reference}</strong> · {vehicle.destination}
                  <small>
                    {vehicle.status === 'DELIVERED'
                      ? text.completed
                      : vehicle.status === 'PLANNED'
                        ? text.awaiting
                        : paused
                          ? text.paused
                          : text.moving}
                  </small>
                </span>
                {arrival ? (
                  <time dateTime={arrival}>
                    {new Intl.DateTimeFormat(enterpriseLocale(language), {
                      hour: '2-digit',
                      minute: '2-digit',
                      timeZone: madridTimeZone,
                    }).format(new Date(arrival))}
                  </time>
                ) : (
                  <small>
                    {vehicle.status === 'DELIVERED'
                      ? text.unknownTime
                      : statusLabel(vehicle.status, text)}
                  </small>
                )}
              </button>
            </li>
          );
        })}
      </ul>
    </section>
  );
}

type OverviewControls = { query: string; sort: FleetSort };

function matchingDeliveries(
  vehicles: FleetVehicle[],
  registry: DemoRegistry,
  query: string,
  filter: FilterStatus,
  sort: FleetSort,
) {
  const normalized = (value: string) =>
    value
      .normalize('NFD')
      .replace(/\p{Diacritic}/gu, '')
      .toLowerCase()
      .trim();
  const original = new Set(selectVehicles(vehicles, query, filter, sort).map((item) => item.id));
  return selectVehicles(vehicles, '', filter, sort).filter((vehicle) => {
    const { driver, truck, cargo } = assignmentFor(registry, vehicle.id);
    return (
      original.has(vehicle.id) ||
      [driver, truck, cargo].some(
        (record) =>
          record && normalized(record.code + ' ' + record.name).includes(normalized(query)),
      )
    );
  });
}

const designCopy = {
  pt: {
    title: 'Central de operações',
    subtitle: 'Acompanhe sua rede de entregas a partir de Madrid.',
    operations: 'Entregas em operação',
    trip: 'Trajeto da entrega',
    load: 'Veículo e carga',
    responsible: 'Motorista responsável',
    dispatch: 'Despachar entrega',
    profile: 'Ver perfil',
    noTruck: 'Caminhão não atribuído',
    noCargo: 'Carga não atribuída',
  },
  en: {
    title: 'Operations control center',
    subtitle: 'Monitor your delivery network from Madrid.',
    operations: 'Deliveries in operation',
    trip: 'Delivery journey',
    load: 'Vehicle and cargo',
    responsible: 'Assigned driver',
    dispatch: 'Dispatch delivery',
    profile: 'View profile',
    noTruck: 'No assigned truck',
    noCargo: 'No assigned cargo',
  },
  es: {
    title: 'Centro de operaciones',
    subtitle: 'Sigue tu red de entregas desde Madrid.',
    operations: 'Entregas en operación',
    trip: 'Trayecto de la entrega',
    load: 'Vehículo y carga',
    responsible: 'Conductor asignado',
    dispatch: 'Despachar entrega',
    profile: 'Ver perfil',
    noTruck: 'Camión sin asignar',
    noCargo: 'Carga sin asignar',
  },
} as const;

function exportDeliveries(vehicles: FleetVehicle[], text: Copy) {
  downloadOperationsCsv(
    operationsCsv(
      [
        text.reference,
        text.csvOrigin,
        text.csvDestination,
        text.status,
        text.csvDistance,
        text.csvProgress,
        text.csvEta,
      ],
      vehicles,
      (status) => statusLabel(status, text),
    ),
  );
}

function OverviewCards({
  vehicles,
  registry,
  language,
  selected,
  onPick,
  track,
  dispatch,
  openDriver,
  paused,
  workspaceId,
  map,
}: {
  vehicles: FleetVehicle[];
  registry: DemoRegistry;
  language: Language;
  selected: FleetVehicle | undefined;
  onPick: (id: string) => void;
  track: (id: string) => void;
  dispatch: (id: string) => void;
  openDriver: (id: string) => void;
  paused: boolean;
  workspaceId: string | undefined;
  map: ReactNode;
}) {
  const text = enterpriseCopy[language];
  const labels = registryCopy[language];
  const t = designCopy[language];
  const v8 = v8Copy[language];
  const [alertFor, setAlertFor] = useState<string>();
  const number = new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 });
  const formatKm = (n: number) => number.format(n) + ' km';
  const assigned = selected ? assignmentFor(registry, selected.id) : undefined;
  const departure = (vehicle: FleetVehicle) => {
    const at = departureFor(workspaceId, vehicle.id);
    return at
      ? new Intl.DateTimeFormat(enterpriseLocale(language), {
          timeZone: madridTimeZone,
          hour: '2-digit',
          minute: '2-digit',
        }).format(new Date(at))
      : v8.unknown;
  };
  return (
    <div className="wj-lab-dashboard">
      <section className="wj-e-panel wj-lab-orders" aria-label={t.operations}>
        <div className="wj-lab-panel-head">
          <h2>{text.total}</h2>
          <span className="wj-e-table-count">{vehicles.length}</span>
        </div>
        <div className="wj-lab-order-stack">
          {vehicles.map((vehicle) => {
            const { driver, truck } = assignmentFor(registry, vehicle.id);
            return (
              <button
                type="button"
                className="wj-lab-order"
                key={vehicle.id}
                aria-pressed={selected?.id === vehicle.id}
                onClick={() => onPick(vehicle.id)}
              >
                <span className="wj-lab-order-top">
                  <strong>{vehicle.reference}</strong>
                  <Badge status={vehicle.status} text={text} />
                </span>
                <span className="wj-lab-order-route">
                  <EnterpriseIcon name="route" />
                  <span>
                    <strong>
                      {vehicle.origin} → {vehicle.destination}
                    </strong>
                    <small>
                      {formatKm(vehicle.road.distanceKm)} · {departure(vehicle)}
                    </small>
                  </span>
                </span>
                <span className="wj-lab-order-driver">
                  <EnterpriseMedia record={driver} kind="driver" language={language} />
                  <span>
                    <strong>{driver?.name ?? v8.noDriver}</strong>
                    <small>{truck?.name ?? t.noTruck}</small>
                  </span>
                  <small>{Math.floor(vehicle.progress * 100)}%</small>
                </span>
                <progress
                  max={1}
                  value={vehicle.progress}
                  data-status={vehicle.status}
                  aria-label={vehicle.reference + ' · ' + text.progress}
                />
              </button>
            );
          })}
          {!vehicles.length && <p className="wj-e-empty">{text.empty}</p>}
        </div>
      </section>
      <div className="wj-lab-center">
        {map}
        {selected && (
          <section className="wj-e-panel wj-lab-journey" aria-label={t.trip}>
            <div className="wj-lab-panel-head">
              <div>
                <h2>{t.trip}</h2>
                <small>
                  {selected.origin} → {selected.destination} · {selected.reference}
                </small>
              </div>
              <button className="wj-lab-link" type="button" onClick={() => track(selected.id)}>
                {text.detail}
              </button>
            </div>
            <dl className="wj-lab-journey-stats">
              <div>
                <dt>{text.distance}</dt>
                <dd>{formatKm(selected.road.distanceKm)}</dd>
              </div>
              <div>
                <dt>{text.remaining}</dt>
                <dd>{formatKm(remainingKm(selected))}</dd>
              </div>
              <div>
                <dt>{text.eta}</dt>
                <dd>{formatDuration(estimatedMinutes(selected))}</dd>
              </div>
            </dl>
            <ol className="wj-lab-timeline">
              {selected.road.stops.map((city, i) => {
                const part = waypointProgress(selected.road, city);
                return (
                  <li key={city + i} data-passed={part !== null && selected.progress >= part}>
                    <i />
                    <strong>{city}</strong>
                    <small>
                      {i === 0
                        ? v8.departure
                        : i === selected.road.stops.length - 1
                          ? text.destination
                          : text.stops}
                    </small>
                  </li>
                );
              })}
            </ol>
            <div className="wj-lab-journey-bottom">
              <span>{text.progress}</span>
              <Progress vehicle={selected} text={text} />
            </div>
          </section>
        )}
      </div>
      <div className="wj-lab-right">
        {selected && assigned ? (
          <>
            <section className="wj-e-panel wj-lab-vehicle" aria-label={t.load}>
              <div className="wj-lab-panel-head">
                <div>
                  <h2>{t.load}</h2>
                  <small>{assigned.truck?.detail ?? '—'}</small>
                </div>
                <Badge status={selected.status} text={text} />
              </div>
              <div className="wj-lab-truck-image">
                <EnterpriseMedia record={assigned.truck} kind="truck" language={language} large />
              </div>
              <div className="wj-lab-truck-name">
                <strong>{assigned.truck?.name ?? t.noTruck}</strong>
                <button className="wj-lab-link" type="button" onClick={() => track(selected.id)}>
                  {text.detail}
                </button>
              </div>
              <dl className="wj-lab-cargo-fields">
                <div>
                  <dt>{labels.product}</dt>
                  <dd>{assigned.cargo?.name ?? t.noCargo}</dd>
                </div>
                <div>
                  <dt>{labels.cargoCode}</dt>
                  <dd>{assigned.cargo?.code ?? '—'}</dd>
                </div>
                <div>
                  <dt>{labels.weight}</dt>
                  <dd>{assigned.cargo ? number.format(assigned.cargo.kg) + ' kg' : '—'}</dd>
                </div>
                <div>
                  <dt>{labels.handling}</dt>
                  <dd>{assigned.cargo?.detail ?? '—'}</dd>
                </div>
              </dl>
            </section>
            <section className="wj-e-panel wj-lab-driver" aria-label={t.responsible}>
              <div className="wj-lab-panel-head">
                <h2>{t.responsible}</h2>
                {assigned.driver && (
                  <button
                    className="wj-lab-link"
                    type="button"
                    onClick={() => openDriver(assigned.driver!.id)}
                  >
                    {t.profile}
                  </button>
                )}
              </div>
              <div className="wj-lab-driver-person">
                <EnterpriseMedia record={assigned.driver} kind="driver" language={language} large />
                <div>
                  <strong>{assigned.driver?.name ?? v8.noDriver}</strong>
                  <small>
                    {assigned.driver?.code ?? '—'} · {assigned.driver?.detail ?? '—'}
                  </small>
                  <Badge status={selected.status} text={text} />
                </div>
              </div>
              <dl className="wj-lab-driver-stats">
                <div>
                  <dt>{text.travelSpeed}</dt>
                  <dd>
                    {selected.status === 'IN_TRANSIT' && !paused ? '80' : '0'} <small>km/h</small>
                  </dd>
                </div>
                <div>
                  <dt>{text.traveled}</dt>
                  <dd>{formatKm(selected.road.distanceKm * selected.progress)}</dd>
                </div>
              </dl>
              <div className="wj-lab-driver-actions">
                <button
                  type="button"
                  className="wj-lab-secondary"
                  aria-expanded={alertFor === selected.id}
                  onClick={() => setAlertFor(alertFor === selected.id ? undefined : selected.id)}
                >
                  {v8.alert}
                </button>
                {selected.status === 'PLANNED' ? (
                  <button
                    type="button"
                    className="wj-e-primary"
                    onClick={() => dispatch(selected.id)}
                  >
                    {text.dispatch}
                  </button>
                ) : (
                  <button type="button" className="wj-e-primary" onClick={() => track(selected.id)}>
                    {text.view}
                  </button>
                )}
              </div>
              {alertFor === selected.id && (
                <DriverTrackingCard
                  key={selected.id}
                  vehicle={selected}
                  registry={registry}
                  language={language}
                  workspaceId={workspaceId}
                  paused={paused}
                  close={() => setAlertFor(undefined)}
                  openDriver={openDriver}
                />
              )}
            </section>
          </>
        ) : (
          <section className="wj-e-panel wj-lab-no-selection">
            <p>{text.noSelection}</p>
          </section>
        )}
      </div>
    </div>
  );
}

function DeliveryTable({
  vehicles,
  text,
  language,
  filter,
  setFilter,
  select,
  dispatch,
  fleetMode = false,
  paused,
  registry,
  openDriver,
  overviewControls,
}: {
  vehicles: FleetVehicle[];
  text: Copy;
  language: Language;
  filter: FilterStatus;
  setFilter: (status: FilterStatus) => void;
  select: (id: string) => void;
  dispatch: (id: string) => void;
  fleetMode?: boolean;
  paused: boolean;
  registry: DemoRegistry;
  openDriver: (id: string) => void;
  overviewControls?: OverviewControls;
}) {
  const [localQuery, setQuery] = useState('');
  const [localSort, setSort] = useState<FleetSort>('reference');
  const query = overviewControls?.query ?? localQuery;
  const sort = overviewControls?.sort ?? localSort;
  const labels = registryCopy[language];
  const matches = matchingDeliveries(vehicles, registry, query, filter, sort);
  const formatKm = (km: number) =>
    new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 }).format(km) +
    ' km';
  return (
    <section
      className="wj-e-panel wj-e-table-panel"
      aria-label={fleetMode ? text.activeFleet : text.total}
    >
      <div className="wj-e-panel-head">
        <h2>
          {fleetMode ? text.activeFleet : text.total}{' '}
          <span className="wj-e-table-count">{matches.length}</span>
        </h2>
        {!overviewControls && (
          <div className="wj-e-table-controls">
            <label className="wj-e-search">
              <EnterpriseIcon name="search" />
              <input
                type="search"
                value={query}
                placeholder={text.search}
                aria-label={text.search}
                onChange={(event) => setQuery(event.currentTarget.value)}
              />
            </label>
            <select
              value={filter}
              aria-label={text.status}
              onChange={(event) => setFilter(event.currentTarget.value as FilterStatus)}
            >
              <option value="ALL">{text.all}</option>
              {statuses.map((status) => (
                <option key={status} value={status}>
                  {statusLabel(status, text)}
                </option>
              ))}
            </select>
            <select
              value={sort}
              aria-label={text.order}
              onChange={(event) => setSort(event.currentTarget.value as FleetSort)}
            >
              <option value="reference">{text.byReference}</option>
              <option value="distance">{text.byDistance}</option>
              <option value="progress">{text.byProgress}</option>
            </select>
            {!fleetMode && (
              <button
                type="button"
                className="wj-e-export"
                disabled={matches.length === 0}
                onClick={() =>
                  downloadOperationsCsv(
                    operationsCsv(
                      [
                        text.reference,
                        text.csvOrigin,
                        text.csvDestination,
                        text.status,
                        text.csvDistance,
                        text.csvProgress,
                        text.csvEta,
                      ],
                      matches,
                      (status) => statusLabel(status, text),
                    ),
                  )
                }
              >
                {text.exportCsv}
              </button>
            )}
          </div>
        )}
      </div>
      <div className="wj-e-table-scroll">
        <table>
          <thead>
            <tr>
              <th>{fleetMode ? text.vehicle : text.reference}</th>
              <th>{text.route}</th>
              <th>
                {labels.driver} / {labels.truck}
              </th>
              <th>{labels.cargo}</th>
              <th>{text.status}</th>
              <th>{fleetMode ? text.traveled : text.distance}</th>
              <th>{text.progress}</th>
              <th>{fleetMode ? text.travelSpeed : text.eta}</th>
              <th>{text.action}</th>
            </tr>
          </thead>
          <tbody>
            {matches.map((vehicle) => {
              const { driver, truck, cargo } = assignmentFor(registry, vehicle.id);
              return (
                <tr key={vehicle.id} data-delivery-status={vehicle.status}>
                  <td>
                    {fleetMode ? (
                      <>
                        <strong>{truck?.code ?? simulatedVehicleCode(vehicle.reference)}</strong>
                        <small>{text.assigned}</small>
                      </>
                    ) : (
                      <strong>{vehicle.reference}</strong>
                    )}
                  </td>
                  <td className="wj-e-route-cell">
                    <span className="wj-e-route-origin">{vehicle.origin}</span>{' '}
                    <span className="wj-e-route-arrow">→</span>{' '}
                    <strong>{vehicle.destination}</strong>
                  </td>
                  <td>
                    {driver && (
                      <button
                        type="button"
                        className="wj-r-table-driver"
                        onClick={() => openDriver(driver.id)}
                      >
                        {driver.name}
                      </button>
                    )}
                    {!fleetMode && <small>{truck?.code}</small>}
                  </td>
                  <td>
                    <strong>{cargo?.code}</strong>
                    <small>{cargo?.name}</small>
                  </td>
                  <td>
                    <Badge status={vehicle.status} text={text} />
                  </td>
                  <td>{formatKm(vehicle.road.distanceKm * (fleetMode ? vehicle.progress : 1))}</td>
                  <td>
                    <Progress vehicle={vehicle} text={text} />
                  </td>
                  <td>
                    {fleetMode
                      ? vehicle.status === 'IN_TRANSIT' && !paused
                        ? '80 km/h'
                        : '0 km/h'
                      : formatDuration(estimatedMinutes(vehicle))}
                  </td>
                  <td className="wj-e-actions">
                    <button type="button" onClick={() => select(vehicle.id)}>
                      {text.view}
                    </button>
                    {vehicle.status === 'PLANNED' && (
                      <button
                        className="wj-e-primary"
                        type="button"
                        onClick={() => dispatch(vehicle.id)}
                      >
                        {text.dispatch}
                      </button>
                    )}
                  </td>
                </tr>
              );
            })}
            {!matches.length && (
              <tr>
                <td colSpan={9} className="wj-e-empty">
                  {text.empty}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}

function Tracking({
  fleet,
  text,
  language,
  selected,
  setSelected,
  registry,
  openDriver,
  workspaceId,
}: {
  fleet: FleetSimulation;
  text: Copy;
  language: Language;
  selected: string | undefined;
  setSelected: (id: string | undefined) => void;
  registry: DemoRegistry;
  openDriver: (id: string) => void;
  workspaceId: string | undefined;
}) {
  const t = v8Copy[language];
  const [hovered, setHovered] = useState<string>();
  const [listMode, setListMode] = useState(false);
  const vehicle = fleet.vehicles.find((item) => item.id === (hovered ?? selected));
  function select(id: string | undefined) {
    setHovered(undefined);
    setSelected(id);
  }
  return (
    <div className="wj-v8-tracking" data-list-mode={listMode}>
      <div className="wj-v8-map-side">
        <div className="wj-v8-mode">
          <button
            type="button"
            aria-pressed={!listMode}
            aria-label={t.mapMode + ' · ' + text.trackingList}
            onClick={() => setListMode(false)}
          >
            {t.mapMode}
          </button>
          <button type="button" aria-pressed={listMode} onClick={() => setListMode(true)}>
            {t.listMode}
          </button>
          <button type="button" aria-pressed={!vehicle} onClick={() => select(undefined)}>
            {text.allRoutes}
          </button>
        </div>
        {!listMode && (
          <DemoFleetMap
            language={language}
            {...(selected ? { selectedId: selected } : {})}
            fallback={<p className="wj-e-empty">{text.noRows}</p>}
            onSelect={select}
            onOverview={() => select(undefined)}
            onInspect={setHovered}
          />
        )}
        {vehicle && (
          <DriverTrackingCard
            key={vehicle.id}
            vehicle={vehicle}
            registry={registry}
            language={language}
            workspaceId={workspaceId}
            paused={fleet.paused}
            close={() => select(undefined)}
            openDriver={openDriver}
          />
        )}
      </div>
      <section className="wj-e-panel wj-v8-tracking-list">
        <h2>
          {t.drivers} ({fleet.vehicles.length})
        </h2>
        {fleet.vehicles.map((item) => {
          const { driver, truck } = assignmentFor(registry, item.id);
          return (
            <button
              type="button"
              key={item.id}
              className="wj-v8-driver-row"
              aria-pressed={item.id === vehicle?.id}
              onClick={() => select(item.id)}
            >
              <EnterpriseMedia record={driver} kind="driver" language={language} />
              <span>
                <strong>{driver?.name ?? t.noDriver}</strong>
                <small>
                  {driver?.code} · {truck?.code}
                </small>
                <small>
                  {item.origin} → {item.destination}
                </small>
                <Badge status={item.status} text={text} />
              </span>
              <span>
                <small>{formatDuration(estimatedMinutes(item))}</small>
                <Progress vehicle={item} text={text} />
              </span>
            </button>
          );
        })}
      </section>
    </div>
  );
}

function Analytics({
  vehicles,
  text,
  language,
  select,
}: {
  vehicles: FleetVehicle[];
  text: Copy;
  language: Language;
  select: (id: string) => void;
}) {
  const metrics = fleetMetrics(vehicles);
  const formatted = new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 });
  const figures = [
    [text.completeRate, Math.round(metrics.completion * 100) + '%'],
    [text.roadNetwork, formatted.format(metrics.totalKm) + ' km'],
    [text.traveled, formatted.format(metrics.traveledKm) + ' km'],
    [text.distanceRemaining, formatted.format(metrics.remainingKm) + ' km'],
  ];
  return (
    <div className="wj-e-analytics">
      <div className="wj-e-kpis">
        {figures.map(([label, value]) => (
          <div className="wj-e-metric" key={label}>
            <h2>{label}</h2>
            <strong>{value}</strong>
          </div>
        ))}
      </div>
      <Performance vehicles={vehicles} text={text} language={language} />
      <section className="wj-e-panel wj-e-route-breakdown">
        <h2>{text.routeBreakdown}</h2>
        {vehicles.map((vehicle) => (
          <button
            type="button"
            className="wj-e-breakdown-row"
            key={vehicle.id}
            onClick={() => select(vehicle.id)}
          >
            <span>
              <strong>
                {vehicle.origin} → {vehicle.destination}
              </strong>
              <small>{vehicle.reference}</small>
            </span>
            <Progress vehicle={vehicle} text={text} />
            <span>{formatted.format(vehicle.road.distanceKm)} km</span>
          </button>
        ))}
      </section>
      <p className="wj-e-note">{text.analyticsNote}</p>
    </div>
  );
}

interface WorkspaceProps {
  workspaceId?: string;
  language: Language;
  completed: ReadonlyMap<string, string | null>;
  failed: boolean;
  onRetry: () => void;
  historyContent: ReactNode;
  children: ReactNode;
}
function WorkspaceView({
  fleet,
  navigation,
  ...props
}: WorkspaceProps & { fleet: FleetSimulation; navigation: EnterpriseNavigation }) {
  const { language, completed, historyContent, workspaceId } = props;
  const text = enterpriseCopy[language];
  const [selected, setSelected] = useState<string>();
  const [filter, setFilter] = useState<FilterStatus>('ALL');
  const [mapFocus, setMapFocus] = useState(false);
  const [overviewQuery, setOverviewQuery] = useState('');
  const [overviewSort, setOverviewSort] = useState<FleetSort>('reference');
  const labels = registryCopy[language];
  const [registry, setRegistry] = useState(() => readRegistry(workspaceId, fleet.vehicles));
  const [selectedDriver, setSelectedDriver] = useState<string>();
  useEffect(() => {
    if (workspaceId) persistRegistry(workspaceId, registry);
  }, [workspaceId, registry]);
  function openDriver(id: string) {
    setSelectedDriver(id);
    navigation.navigate('driverAnalysis');
  }

  function track(id: string) {
    if (!fleet.vehicles.some((vehicle) => vehicle.id === id)) return;
    setSelected(id);
    navigation.navigate('tracking');
  }
  function changePage(page: EnterprisePage, status: FilterStatus) {
    setFilter(status);
    navigation.navigate(page);
  }

  const renderTable = (fleetMode: boolean, overviewControls?: OverviewControls) => (
    <DeliveryTable
      vehicles={fleet.vehicles}
      text={text}
      language={language}
      filter={filter}
      setFilter={setFilter}
      select={track}
      dispatch={fleet.dispatch}
      fleetMode={fleetMode}
      paused={fleet.paused}
      registry={registry}
      openDriver={openDriver}
      {...(overviewControls ? { overviewControls } : {})}
    />
  );

  const design = designCopy[language];
  const matches = matchingDeliveries(fleet.vehicles, registry, overviewQuery, filter, overviewSort);
  const overviewVehicle =
    matches.find((item) => item.id === selected) ??
    matches.find((item) => item.status === 'IN_TRANSIT') ??
    matches[0];
  const planned = fleet.vehicles.find((item) => item.status === 'PLANNED');

  return (
    <div data-enterprise-workspace className="wj-e-workspace">
      {navigation.page === 'overview' && (
        <>
          <div className="wj-lab-title-row">
            <div>
              <h2>{design.title}</h2>
              <p>{design.subtitle}</p>
            </div>
            <div className="wj-lab-utilities">
              <button
                className="wj-e-registry-kpi wj-e-panel"
                type="button"
                onClick={() => navigation.navigate('drivers')}
              >
                <EnterpriseIcon name="drivers" />
                <span>
                  <small>{labels.drivers}</small>
                  <strong>{registry.drivers.length}</strong>
                </span>
              </button>
              <button
                className="wj-e-registry-kpi wj-e-panel"
                type="button"
                onClick={() => navigation.navigate('trucks')}
              >
                <EnterpriseIcon name="fleet" />
                <span>
                  <small>{labels.trucks}</small>
                  <strong>{registry.trucks.length}</strong>
                </span>
              </button>
              {workspaceId && <SpainWeatherTile language={language} />}
            </div>
          </div>
          <Kpis
            vehicles={fleet.vehicles}
            text={text}
            onFilter={(status) => changePage('deliveries', status)}
          />
          <div className="wj-lab-toolbar">
            <div className="wj-lab-toolbar-title">
              <EnterpriseIcon name="deliveries" />
              <strong>{design.operations}</strong>
              <span className="wj-e-table-count">{matches.length}</span>
            </div>
            <div className="wj-lab-toolbar-controls">
              <label className="wj-e-search">
                <EnterpriseIcon name="search" />
                <input
                  type="search"
                  value={overviewQuery}
                  placeholder={v8Copy[language].search}
                  aria-label={text.search}
                  onChange={(event) => setOverviewQuery(event.currentTarget.value)}
                />
              </label>
              <select
                aria-label={text.status}
                value={filter}
                onChange={(event) => setFilter(event.currentTarget.value as FilterStatus)}
              >
                <option value="ALL">{text.all}</option>
                {statuses.map((status) => (
                  <option key={status} value={status}>
                    {statusLabel(status, text)}
                  </option>
                ))}
              </select>
              <select
                aria-label={text.order}
                value={overviewSort}
                onChange={(event) => setOverviewSort(event.currentTarget.value as FleetSort)}
              >
                <option value="reference">{text.byReference}</option>
                <option value="distance">{text.byDistance}</option>
                <option value="progress">{text.byProgress}</option>
              </select>
              <button
                className="wj-lab-secondary"
                type="button"
                disabled={!matches.length}
                onClick={() => exportDeliveries(matches, text)}
              >
                {text.exportCsv}
              </button>
              <button
                className="wj-e-primary"
                type="button"
                disabled={!planned}
                onClick={() => {
                  if (planned) {
                    setSelected(planned.id);
                    fleet.dispatch(planned.id);
                    setFilter('ALL');
                    setOverviewQuery('');
                  }
                }}
              >
                {design.dispatch}
              </button>
            </div>
          </div>
          <div className="wj-e-overview-grid" data-map-focus={mapFocus}>
            <div className="wj-e-overview-main">
              <OverviewCards
                vehicles={matches}
                registry={registry}
                language={language}
                selected={overviewVehicle}
                onPick={setSelected}
                track={track}
                dispatch={fleet.dispatch}
                openDriver={openDriver}
                paused={fleet.paused}
                workspaceId={workspaceId}
                map={
                  <DemoFleetMap
                    language={language}
                    fallback={<p className="wj-e-empty">{text.noRows}</p>}
                    onSelect={track}
                    expanded={mapFocus}
                    onToggleFocus={() => setMapFocus((previous) => !previous)}
                  />
                }
              />
              <EnterpriseDistanceCharts
                vehicles={fleet.vehicles}
                language={language}
                select={track}
              />
              {renderTable(false, { query: overviewQuery, sort: overviewSort })}
            </div>
            <aside>
              <Performance vehicles={fleet.vehicles} text={text} language={language} />
              <NextArrivals
                vehicles={fleet.vehicles}
                text={text}
                select={track}
                dispatch={fleet.dispatch}
                openDeliveries={() => changePage('deliveries', 'ALL')}
              />
              <DriverSpotlight
                registry={registry}
                vehicles={fleet.vehicles}
                language={language}
                openDriver={openDriver}
              />
              <RouteMonitor
                vehicles={fleet.vehicles}
                text={text}
                language={language}
                select={track}
                openTracking={() => {
                  setSelected(undefined);
                  navigation.navigate('tracking');
                }}
              />
              <Activity
                vehicles={fleet.vehicles}
                text={text}
                language={language}
                completed={completed}
                paused={fleet.paused}
                select={track}
              />
            </aside>
          </div>
        </>
      )}
      {navigation.page === 'tracking' && (
        <Tracking
          fleet={fleet}
          text={text}
          language={language}
          selected={selected}
          setSelected={setSelected}
          registry={registry}
          openDriver={openDriver}
          workspaceId={workspaceId}
        />
      )}
      {navigation.page === 'deliveries' && (
        <>
          <Kpis vehicles={fleet.vehicles} text={text} onFilter={setFilter} />
          {renderTable(false)}
        </>
      )}
      {navigation.page === 'fleet' && (
        <>
          <Kpis vehicles={fleet.vehicles} text={text} onFilter={setFilter} />
          {renderTable(true)}
        </>
      )}
      {(navigation.page === 'drivers' ||
        navigation.page === 'trucks' ||
        navigation.page === 'cargo') && (
        <EnterpriseRegistryPage
          key={navigation.page}
          kind={navigation.page}
          registry={registry}
          vehicles={fleet.vehicles}
          language={language}
          update={setRegistry}
          openDriver={openDriver}
        />
      )}
      {navigation.page === 'driverAnalysis' && (
        <DriverAnalysis
          registry={registry}
          vehicles={fleet.vehicles}
          language={language}
          selected={selectedDriver}
          selectDriver={setSelectedDriver}
          track={track}
          completed={completed}
          workspaceId={workspaceId}
        />
      )}
      {navigation.page === 'history' &&
        (workspaceId ? (
          <EnterpriseHistory
            registry={registry}
            vehicles={fleet.vehicles}
            completed={completed}
            language={language}
            workspaceId={workspaceId}
            track={track}
            openDriver={openDriver}
          />
        ) : (
          <div className="wj-e-history">{historyContent ?? <p>{text.historyEmpty}</p>}</div>
        ))}
      {navigation.page === 'analytics' && (
        <Analytics vehicles={fleet.vehicles} text={text} language={language} select={track} />
      )}
    </div>
  );
}

export function EnterpriseWorkspace(props: WorkspaceProps) {
  const navigation = useContext(EnterpriseNavigationContext);
  const fleet = useContext(FleetSimulationContext);
  if (!navigation || !fleet) return <>{props.children}</>;
  const { failed, onRetry, language } = props;
  const text = enterpriseCopy[language];
  if (failed || fleet.error || !fleet.ready)
    return (
      <div
        data-enterprise-workspace
        className="wj-e-panel wj-e-loading"
        role={failed || fleet.error ? 'alert' : 'status'}
      >
        <p>{failed || fleet.error ? text.error : text.loading}</p>
        {(failed || fleet.error) && (
          <button type="button" className="wj-e-primary" onClick={failed ? onRetry : fleet.retry}>
            {text.retry}
          </button>
        )}
      </div>
    );

  return <WorkspaceView key={props.workspaceId} {...props} fleet={fleet} navigation={navigation} />;
}

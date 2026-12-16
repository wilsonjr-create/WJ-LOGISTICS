import { useContext, useState } from 'react';
import type { ReactNode } from 'react';
import type { Language } from '../institutional/content';
import { EnterpriseNavigationContext } from './enterpriseNavigation';
import type { EnterpriseNavigation, EnterprisePage } from './enterpriseNavigation';
import { FleetSimulationContext } from './fleetSimulationContext';
import type { FleetSimulation, FleetVehicle } from './fleetSimulationContext';
import { DemoFleetMap } from './DemoFleetMap';
import { EnterpriseIcon } from './EnterpriseIcon';
import { enterpriseCopy } from './enterpriseCopy';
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
}: {
  vehicles: FleetVehicle[];
  text: Copy;
  onFilter: (status: FilterStatus) => void;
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
    <div className="wj-e-kpis">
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
          <span>
            <span className="wj-e-kpi-name">{row.label}</span>
            <strong>{row.n}</strong>
            <small>{row.detail}</small>
          </span>
        </button>
      ))}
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
      <div className="wj-e-performance-head">
        <h2>{text.performance}</h2>
        <span className="wj-e-rate">
          {Math.round(completion * 100)}% <small>{text.completion.toLowerCase()}</small>
        </span>
      </div>
      <div className="wj-e-stacked" aria-label={text.performance}>
        {statuses
          .filter((status) => counts[status] > 0)
          .map((status) => (
            <div key={status} data-status={status} style={{ flexGrow: counts[status] }}>
              {counts[status]} ({Math.round((counts[status] / Math.max(1, total)) * 100)}%)
            </div>
          ))}
      </div>
      <div className="wj-e-legend">
        {statuses.map((status) => (
          <span key={status}>
            <i data-status={status} />
            {statusLabel(status, text)} ({counts[status]})
          </span>
        ))}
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
}) {
  const [query, setQuery] = useState('');
  const [sort, setSort] = useState<FleetSort>('reference');
  const matches = selectVehicles(vehicles, query, filter, sort);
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
          {fleetMode ? text.activeFleet : text.total} <span>({matches.length})</span>
        </h2>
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
        </div>
      </div>
      <div className="wj-e-table-scroll">
        <table>
          <thead>
            <tr>
              <th>{fleetMode ? text.vehicle : text.reference}</th>
              <th>{text.route}</th>
              <th>{text.status}</th>
              <th>{fleetMode ? text.traveled : text.distance}</th>
              <th>{text.progress}</th>
              <th>{fleetMode ? text.travelSpeed : text.eta}</th>
              <th>{text.action}</th>
            </tr>
          </thead>
          <tbody>
            {matches.map((vehicle) => (
              <tr key={vehicle.id} data-delivery-status={vehicle.status}>
                <td>
                  {fleetMode ? (
                    <>
                      <strong>{simulatedVehicleCode(vehicle.reference)}</strong>
                      <small>{text.assigned}</small>
                    </>
                  ) : (
                    <strong>{vehicle.reference}</strong>
                  )}
                </td>
                <td className="wj-e-route-cell">
                  {vehicle.origin} → {vehicle.destination}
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
            ))}
            {!matches.length && (
              <tr>
                <td colSpan={7} className="wj-e-empty">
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
}: {
  fleet: FleetSimulation;
  text: Copy;
  language: Language;
  selected: string | undefined;
  setSelected: (id: string | undefined) => void;
}) {
  const vehicle = fleet.vehicles.find((item) => item.id === selected);
  return (
    <div className="wj-e-tracking">
      <section className="wj-e-panel wj-e-tracking-list">
        <h2>{text.trackingList}</h2>
        <button
          type="button"
          className="wj-e-all"
          aria-pressed={!vehicle}
          onClick={() => setSelected(undefined)}
        >
          {text.allRoutes}
        </button>
        {fleet.vehicles.map((item) => (
          <button
            className="wj-e-tracking-card"
            type="button"
            key={item.id}
            aria-pressed={item.id === selected}
            onClick={() => setSelected(item.id)}
          >
            <strong>
              {item.origin} → {item.destination}
            </strong>
            <small>{item.reference}</small>
            <Badge status={item.status} text={text} />
            <Progress vehicle={item} text={text} />
          </button>
        ))}
      </section>
      <div className="wj-e-tracking-map">
        <DemoFleetMap
          language={language}
          {...(vehicle ? { selectedId: vehicle.id } : {})}
          fallback={<p className="wj-e-empty">{text.noRows}</p>}
          onSelect={setSelected}
          onOverview={() => setSelected(undefined)}
        />
        {vehicle && (
          <section className="wj-e-panel wj-e-detail">
            <div>
              <h2>{text.detail}</h2>
              <strong>{simulatedVehicleCode(vehicle.reference)}</strong>
              <small>{text.assigned}</small>
            </div>
            <div>
              <h3>{text.remaining}</h3>
              <strong>{Math.ceil(remainingKm(vehicle))} km</strong>
            </div>
            <div>
              <h3>{text.stops}</h3>
              <ol className="wj-e-stops">
                {vehicle.road.stops.map((stop, i) => (
                  <li key={i + ':' + stop}>{stop}</li>
                ))}
              </ol>
            </div>
          </section>
        )}
      </div>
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
  const { language, completed, failed, onRetry, historyContent } = props;
  const text = enterpriseCopy[language];
  const [selected, setSelected] = useState<string>();
  const [filter, setFilter] = useState<FilterStatus>('ALL');

  function track(id: string) {
    if (!fleet.vehicles.some((vehicle) => vehicle.id === id)) return;
    setSelected(id);
    navigation.navigate('tracking');
  }
  function changePage(page: EnterprisePage, status: FilterStatus) {
    setFilter(status);
    navigation.navigate(page);
  }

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

  const renderTable = (fleetMode: boolean) => (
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
    />
  );

  return (
    <div data-enterprise-workspace className="wj-e-workspace">
      {navigation.page === 'overview' && (
        <>
          <Kpis
            vehicles={fleet.vehicles}
            text={text}
            onFilter={(status) => changePage('deliveries', status)}
          />
          <div className="wj-e-overview-grid">
            <DemoFleetMap
              language={language}
              fallback={<p className="wj-e-empty">{text.noRows}</p>}
              onSelect={track}
            />
            <aside>
              <Performance vehicles={fleet.vehicles} text={text} language={language} />
              <NextArrivals
                vehicles={fleet.vehicles}
                text={text}
                select={track}
                dispatch={fleet.dispatch}
                openDeliveries={() => changePage('deliveries', 'ALL')}
              />
            </aside>
          </div>
          <div className="wj-e-bottom-grid">
            {renderTable(false)}
            <Activity
              vehicles={fleet.vehicles}
              text={text}
              language={language}
              completed={completed}
              paused={fleet.paused}
              select={track}
            />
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
      {navigation.page === 'history' && (
        <div className="wj-e-history">{historyContent ?? <p>{text.historyEmpty}</p>}</div>
      )}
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
  return <WorkspaceView {...props} fleet={fleet} navigation={navigation} />;
}

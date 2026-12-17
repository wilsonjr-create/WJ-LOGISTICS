import { lazy, Suspense, useState } from 'react';
import type { FormEvent } from 'react';
import type { Language } from '../institutional/content';
import type { FleetVehicle } from './fleetSimulationContext';
import {
  assignRoute,
  assignmentFor,
  driverRoutes,
  linked,
  removeRegistryRecord,
  saveRegistryRecord,
} from './demoRegistry';
import type {
  DemoRegistry,
  RegistryKind,
  RegistryRecord,
  RegistryResult,
  RouteAssignment,
} from './demoRegistry';
import { enterpriseLocale } from './enterpriseLocale';
import { estimatedMinutes, fleetMetrics } from './enterpriseMetrics';
import { enterpriseCopy } from './enterpriseCopy';
import { registryCopy } from './registryCopy';
import { EnterpriseIcon } from './EnterpriseIcon';
import { EnterpriseMedia } from './EnterpriseMedia';
import { v8Copy } from './enterpriseV8Copy';
import { departureFor } from './operationalLog';
import { simulatedTravelMinutes, waypointProgress } from './enterpriseV8';
import { madridTimeZone } from './enterpriseLocale';

const RoadMap = lazy(() => import('./RoadMapView'));

type SharedProps = {
  registry: DemoRegistry;
  language: Language;
  vehicles: FleetVehicle[];
  update: (next: DemoRegistry) => void;
};
type Labels = (typeof registryCopy)[Language];
const emptyRecord = (): RegistryRecord => ({
  id: crypto.randomUUID(),
  code: '',
  name: '',
  detail: '',
  kg: 0,
});
const fields = (kind: RegistryKind, text: Labels) => ({
  name: kind === 'drivers' ? text.driverName : kind === 'trucks' ? text.truckModel : text.product,
  detail: kind === 'drivers' ? text.license : kind === 'trucks' ? text.plate : text.handling,
  kg: kind === 'trucks' ? text.capacity : text.weight,
});
const statusLabel = (vehicle: FleetVehicle, language: Language) =>
  ({
    PLANNED: enterpriseCopy[language].planned,
    IN_TRANSIT: enterpriseCopy[language].transit,
    DELIVERED: enterpriseCopy[language].delivered,
  })[vehicle.status];
const formatETA = (vehicle: FleetVehicle) => {
  const minutes = estimatedMinutes(vehicle);
  return minutes === null
    ? '—'
    : minutes >= 60
      ? Math.floor(minutes / 60) + ' h ' + (minutes % 60) + ' min'
      : minutes + ' min';
};
function RegistryForm({
  kind,
  text,
  initial,
  save,
  cancel,
}: {
  kind: RegistryKind;
  text: Labels;
  initial: RegistryRecord;
  save: (record: RegistryRecord) => void;
  cancel: () => void;
}) {
  const [value, setValue] = useState(initial);
  const labels = fields(kind, text);
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    save(value);
  }
  return (
    <form className="wj-e-panel wj-r-form" onSubmit={submit}>
      <h2>{initial.code ? text.edit : text.newRecord}</h2>
      <label>
        {text.code}
        <input
          required
          maxLength={64}
          value={value.code}
          onChange={(event) => setValue((previous) => ({ ...previous, code: event.target.value }))}
        />
      </label>
      <label>
        {labels.name}
        <input
          required
          maxLength={80}
          value={value.name}
          onChange={(event) => setValue((previous) => ({ ...previous, name: event.target.value }))}
        />
      </label>
      <label>
        {labels.detail}
        <input
          required
          maxLength={80}
          value={value.detail}
          onChange={(event) =>
            setValue((previous) => ({ ...previous, detail: event.target.value }))
          }
        />
      </label>
      {kind !== 'drivers' && (
        <label>
          {labels.kg}
          <input
            type="number"
            required
            min={1}
            max={100000}
            step={1}
            value={value.kg || ''}
            onChange={(event) =>
              setValue((previous) => ({ ...previous, kg: Number(event.target.value) }))
            }
          />
        </label>
      )}
      <div className="wj-r-form-actions">
        <button type="submit" className="wj-e-primary">
          {text.save}
        </button>
        <button type="button" className="wj-r-secondary" onClick={cancel}>
          {text.cancel}
        </button>
      </div>
    </form>
  );
}

function AssignmentEditor({ registry, vehicles, language, update }: SharedProps) {
  const text = registryCopy[language];
  const planned = vehicles.filter((vehicle) => vehicle.status === 'PLANNED');
  const [selected, setSelected] = useState('');
  const [draft, setDraft] = useState<RouteAssignment>();
  const [message, setMessage] = useState<{ error: boolean; text: string }>();
  const current = planned.find((vehicle) => vehicle.id === selected);
  function select(id: string) {
    setSelected(id);
    setDraft(registry.assignments.find((item) => item.deliveryId === id));
    setMessage(undefined);
  }
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!draft) return;
    const result = assignRoute(registry, vehicles, draft);
    if ('error' in result) setMessage({ error: true, text: text.errors[result.error] });
    else {
      update(result.value);
      setMessage({ error: false, text: text.assigned });
    }
  }
  return (
    <section className="wj-e-panel wj-r-assign">
      <h2>{text.assignments}</h2>
      <p className="wj-r-hint">{text.assignmentNote}</p>
      {!planned.length ? (
        <p className="wj-e-empty">{text.noPlanned}</p>
      ) : (
        <form onSubmit={submit}>
          <label>
            {text.selectDelivery}
            <select value={selected} onChange={(event) => select(event.target.value)}>
              <option value="">—</option>
              {planned.map((vehicle) => (
                <option key={vehicle.id} value={vehicle.id}>
                  {vehicle.reference} · Madrid → {vehicle.destination}
                </option>
              ))}
            </select>
          </label>
          {current && draft && (
            <div className="wj-r-assign-fields">
              {(
                [
                  { kind: 'drivers', id: 'driverId', label: text.driver },
                  { kind: 'trucks', id: 'truckId', label: text.truck },
                  { kind: 'cargo', id: 'cargoId', label: text.cargo },
                ] as const
              ).map((field) => (
                <label key={field.id}>
                  {field.label}
                  <select
                    required
                    value={draft[field.id]}
                    onChange={(event) => {
                      const id = event.target.value;
                      setDraft((previous) =>
                        previous ? { ...previous, [field.id]: id } : previous,
                      );
                    }}
                  >
                    {registry[field.kind].map((item) => (
                      <option value={item.id} key={item.id}>
                        {item.code} · {item.name}
                      </option>
                    ))}
                  </select>
                </label>
              ))}
              <button className="wj-e-primary" type="submit">
                {text.assign}
              </button>
            </div>
          )}
          {message && (
            <p
              role={message.error ? 'alert' : 'status'}
              className="wj-r-feedback"
              data-error={message.error}
            >
              {message.text}
            </p>
          )}
        </form>
      )}
    </section>
  );
}

export function EnterpriseRegistryPage({
  kind,
  registry,
  language,
  vehicles,
  update,
  openDriver,
}: SharedProps & { kind: RegistryKind; openDriver: (id: string) => void }) {
  const text = registryCopy[language];
  const labels = fields(kind, text);
  const [query, setQuery] = useState('');
  const [editing, setEditing] = useState<RegistryRecord>();
  const [message, setMessage] = useState<{ error: boolean; text: string }>();
  const matches = registry[kind].filter((item) =>
    (item.code + ' ' + item.name + ' ' + item.detail)
      .toLocaleLowerCase()
      .includes(query.trim().toLocaleLowerCase()),
  );
  function complete(result: RegistryResult, close: boolean) {
    if ('error' in result) setMessage({ error: true, text: text.errors[result.error] });
    else {
      update(result.value);
      setMessage({ error: false, text: text.saved });
      if (close) setEditing(undefined);
    }
  }
  return (
    <div className="wj-r-page">
      <p className="wj-r-hint">{text.fictional}</p>
      <div className="wj-r-layout" data-editing={Boolean(editing)}>
        <section className="wj-e-panel wj-r-ledger">
          <div className="wj-e-panel-head">
            <h2>
              {text[kind]} <span>{matches.length}</span>
            </h2>
            <div className="wj-e-table-controls">
              <label className="wj-e-search">
                <EnterpriseIcon name="search" />
                <input
                  type="search"
                  aria-label={text.search}
                  placeholder={text.search}
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                />
              </label>
              <button
                type="button"
                className="wj-e-primary"
                onClick={() => {
                  setEditing(emptyRecord());
                  setMessage(undefined);
                }}
              >
                {text.newRecord}
              </button>
            </div>
          </div>
          <div className="wj-e-table-scroll">
            <table>
              <thead>
                <tr>
                  <th>{text.code}</th>
                  <th>{labels.name}</th>
                  <th>{labels.detail}</th>
                  {kind !== 'drivers' && <th>{labels.kg}</th>}
                  <th>{text.status}</th>
                  <th>{enterpriseCopy[language].action}</th>
                </tr>
              </thead>
              <tbody>
                {matches.map((item) => (
                  <tr key={item.id}>
                    <td>{item.code}</td>
                    <td>
                      <span className="wj-v8-registry-media">
                        {kind !== 'cargo' && (
                          <EnterpriseMedia
                            record={item}
                            kind={kind === 'drivers' ? 'driver' : 'truck'}
                            language={language}
                          />
                        )}
                        <strong>{item.name}</strong>
                      </span>
                    </td>
                    <td>{item.detail}</td>
                    {kind !== 'drivers' && (
                      <td>{new Intl.NumberFormat(enterpriseLocale(language)).format(item.kg)}</td>
                    )}
                    <td>
                      <span className="wj-r-state" data-linked={linked(registry, kind, item.id)}>
                        {linked(registry, kind, item.id) ? text.linked : text.unlinked}
                      </span>
                    </td>
                    <td>
                      <div className="wj-r-actions">
                        {kind === 'drivers' && (
                          <button type="button" onClick={() => openDriver(item.id)}>
                            {text.viewProfile}
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => {
                            setEditing(item);
                            setMessage(undefined);
                          }}
                        >
                          {text.edit}
                        </button>
                        <button
                          type="button"
                          disabled={linked(registry, kind, item.id)}
                          onClick={() =>
                            complete(
                              removeRegistryRecord(registry, kind, item.id),
                              editing?.id === item.id,
                            )
                          }
                        >
                          {text.remove}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
                {!matches.length && (
                  <tr>
                    <td colSpan={kind === 'drivers' ? 5 : 6}>{text.noRecords}</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </section>
        {editing && (
          <RegistryForm
            key={editing.id}
            kind={kind}
            text={text}
            initial={editing}
            save={(record) => complete(saveRegistryRecord(registry, kind, record), true)}
            cancel={() => {
              setEditing(undefined);
              setMessage(undefined);
            }}
          />
        )}
      </div>
      {message && (
        <p
          role={message.error ? 'alert' : 'status'}
          className="wj-r-feedback"
          data-error={message.error}
        >
          {message.text}
        </p>
      )}
      {kind === 'cargo' && (
        <AssignmentEditor
          registry={registry}
          vehicles={vehicles}
          language={language}
          update={update}
        />
      )}
    </div>
  );
}

function AssignmentFacts({
  registry,
  vehicle,
  language,
}: {
  registry: DemoRegistry;
  vehicle: FleetVehicle;
  language: Language;
}) {
  const text = registryCopy[language];
  const { truck, cargo } = assignmentFor(registry, vehicle.id);
  return (
    <dl className="wj-r-facts">
      <div>
        <dt>{text.truck}</dt>
        <dd>
          {truck?.code ?? '—'}
          <small>
            {truck?.name} · {truck?.detail}
          </small>
        </dd>
      </div>
      <div>
        <dt>{text.product}</dt>
        <dd>
          {cargo?.name ?? '—'}
          <small>
            {cargo?.code} ·{' '}
            {cargo?.kg
              ? new Intl.NumberFormat(enterpriseLocale(language)).format(cargo.kg) + ' kg'
              : '—'}
          </small>
        </dd>
      </div>
      <div>
        <dt>{text.reference}</dt>
        <dd>{vehicle.reference}</dd>
      </div>
      <div>
        <dt>{text.eta}</dt>
        <dd>{formatETA(vehicle)}</dd>
      </div>
    </dl>
  );
}

export function DriverSpotlight({
  registry,
  vehicles,
  language,
  openDriver,
}: {
  registry: DemoRegistry;
  vehicles: FleetVehicle[];
  language: Language;
  openDriver: (id: string) => void;
}) {
  const text = registryCopy[language];
  const vehicle =
    vehicles.find((item) => item.status === 'IN_TRANSIT') ??
    vehicles.find((item) => item.status === 'PLANNED') ??
    vehicles[0];
  const driver = vehicle ? assignmentFor(registry, vehicle.id).driver : undefined;
  if (!vehicle || !driver) return null;
  return (
    <section className="wj-e-panel wj-r-spotlight">
      <div className="wj-r-profile-head">
        <EnterpriseMedia record={driver} kind="driver" language={language} />
        <div>
          <h2>{driver.name}</h2>
          <small>{driver.code}</small>
        </div>
        <span className="wj-e-status" data-status={vehicle.status}>
          {statusLabel(vehicle, language)}
        </span>
      </div>
      <p className="wj-r-journey">Madrid → {vehicle.destination}</p>
      <AssignmentFacts registry={registry} vehicle={vehicle} language={language} />
      <div className="wj-r-spot-progress">
        <progress value={vehicle.progress} max={1} aria-label={text.progress} />
        <strong>{Math.floor(vehicle.progress * 100)}%</strong>
      </div>
      <button type="button" className="wj-r-profile-link" onClick={() => openDriver(driver.id)}>
        {text.viewProfile}
        <EnterpriseIcon name="arrow" />
      </button>
    </section>
  );
}

export function DriverAnalysis({
  registry,
  vehicles,
  language,
  selected,
  selectDriver,
  track,
  completed = new Map(),
  workspaceId,
}: {
  registry: DemoRegistry;
  vehicles: FleetVehicle[];
  language: Language;
  selected: string | undefined;
  selectDriver: (id: string) => void;
  track: (id: string) => void;
  completed?: ReadonlyMap<string, string | null>;
  workspaceId?: string | undefined;
}) {
  const text = registryCopy[language],
    t = v8Copy[language];
  const driver = registry.drivers.find((item) => item.id === selected) ?? registry.drivers[0];
  const records = driver ? driverRoutes(registry, vehicles, driver.id) : [];
  const [selectedRoute, setSelectedRoute] = useState('');
  const vehicle =
    records.find((item) => item.id === selectedRoute) ??
    records.find((item) => item.status === 'IN_TRANSIT') ??
    records[0];
  const { truck } = vehicle ? assignmentFor(registry, vehicle.id) : { truck: undefined };
  const metrics = fleetMetrics(records);
  const number = new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 });
  const fmt = new Intl.DateTimeFormat(enterpriseLocale(language), {
    timeZone: madridTimeZone,
    dateStyle: 'short',
    timeStyle: 'short',
  });
  const date = (value: string | null | undefined) =>
    value ? fmt.format(new Date(value)) : t.unknown;
  const minutes = records.reduce((total, item) => total + simulatedTravelMinutes(item), 0);
  const maintenance =
    truck && truck.id.startsWith('truck-') ? [t.inspection, t.brakes, t.tires] : [];
  // Fixed dates are fictional sample service records; do not represent observed maintenance.
  const maintenanceDates = ['2026-12-10T12:00:00Z', '2026-11-25T12:00:00Z', '2026-11-04T12:00:00Z'];
  return (
    <div className="wj-v8-analysis">
      <section className="wj-e-panel wj-r-driver-list">
        <h2>{text.drivers}</h2>
        {registry.drivers.map((item) => (
          <button
            key={item.id}
            type="button"
            aria-pressed={driver?.id === item.id}
            onClick={() => {
              setSelectedRoute('');
              selectDriver(item.id);
            }}
          >
            <EnterpriseMedia record={item} kind="driver" language={language} />
            <span>
              <strong>{item.name}</strong>
              <small>{item.code}</small>
            </span>
            <EnterpriseIcon name="arrow" />
          </button>
        ))}
      </section>
      <div className="wj-r-analysis-main">
        {driver && (
          <div className="wj-v8-profile-grid">
            <section className="wj-e-panel wj-v8-profile">
              <EnterpriseMedia record={driver} kind="driver" language={language} large />
              <div>
                <h2>{driver.name}</h2>
                <p>
                  {driver.code} · {text.license}: {driver.detail}
                </p>
                <h3>{t.assignedTruck}</h3>
                <div className="wj-v8-truck-line">
                  <EnterpriseMedia record={truck} kind="truck" language={language} />
                  <span>
                    <strong>{truck?.name ?? '—'}</strong>
                    <small>{truck?.detail}</small>
                  </span>
                </div>
              </div>
            </section>
            <section className="wj-v8-driver-metrics">
              {[
                [text.completed, metrics.counts.DELIVERED],
                [text.traveled, number.format(metrics.traveledKm) + ' km'],
                [t.duration, Math.floor(minutes / 60) + ' h ' + (minutes % 60) + ' min'],
              ].map(([label, value]) => (
                <div className="wj-e-panel wj-e-metric" key={label}>
                  <span>{label}</span>
                  <strong>{value}</strong>
                </div>
              ))}
            </section>
            <section className="wj-e-panel wj-v8-maintenance">
              <h2>{t.maintenance}</h2>
              <small>
                {truck?.detail} · {t.fixture}
              </small>
              {maintenance.length ? (
                <ol>
                  {maintenance.map((item, index) => (
                    <li key={item}>
                      <time>
                        {new Intl.DateTimeFormat(enterpriseLocale(language), {
                          timeZone: madridTimeZone,
                          dateStyle: 'medium',
                        }).format(new Date(maintenanceDates[index]!))}
                      </time>
                      <strong>{item}</strong>
                    </li>
                  ))}
                </ol>
              ) : (
                <p>{t.noMaintenance}</p>
              )}
            </section>
          </div>
        )}
        {vehicle && (
          <section className="wj-e-panel wj-v8-trip">
            <header>
              <h2>{text.routeDetail}</h2>
              <select
                value={vehicle.id}
                aria-label={t.trips}
                onChange={(event) => setSelectedRoute(event.target.value)}
              >
                {records.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.origin} → {item.destination} · {item.reference}
                  </option>
                ))}
              </select>
            </header>
            <div className="wj-v8-trip-detail">
              <div className="wj-v8-route-mini">
                <h3>{t.routeMap}</h3>
                <Suspense fallback={<p>…</p>}>
                  <RoadMap vehicles={[vehicle]} language={language} selected onSelect={track} />
                </Suspense>
                <div className="wj-v8-road-diagram">
                  {vehicle.road.stops.map((city, i) => (
                    <span
                      key={city + i}
                      data-reached={(waypointProgress(vehicle.road, city) ?? 1) <= vehicle.progress}
                    >
                      <i />
                      {city}
                    </span>
                  ))}
                </div>
                <button type="button" className="wj-r-secondary" onClick={() => track(vehicle.id)}>
                  {text.tracking}
                </button>
              </div>
              <div>
                <div className="wj-r-route-head">
                  <h2>
                    {vehicle.origin} → {vehicle.destination}
                  </h2>
                  <span className="wj-e-status" data-status={vehicle.status}>
                    {statusLabel(vehicle, language)}
                  </span>
                </div>
                <AssignmentFacts registry={registry} vehicle={vehicle} language={language} />
                <div className="wj-r-spot-progress">
                  <progress value={vehicle.progress} max={1} aria-label={text.progress} />
                  <strong>{Math.floor(vehicle.progress * 100)}%</strong>
                </div>
                <dl className="wj-v8-card-stats">
                  <div>
                    <dt>{t.departure}</dt>
                    <dd>{date(departureFor(workspaceId, vehicle.id))}</dd>
                  </div>
                  <div>
                    <dt>{t.arrival}</dt>
                    <dd>{date(completed.get(vehicle.id))}</dd>
                  </div>
                  <div>
                    <dt>{t.km}</dt>
                    <dd>{number.format(vehicle.road.distanceKm)} km</dd>
                  </div>
                </dl>
              </div>
            </div>
          </section>
        )}
        {!records.length && (
          <section className="wj-e-panel wj-r-route-detail">
            <p className="wj-e-empty">{text.noRoute}</p>
          </section>
        )}
      </div>
      <section className="wj-e-panel wj-v8-driver-trips">
        <h2>{t.trips}</h2>
        <div className="wj-e-table-scroll">
          <table>
            <thead>
              <tr>
                {[t.route, text.truck, text.product, t.departure, t.arrival, t.km, text.status].map(
                  (label) => (
                    <th key={label}>{label}</th>
                  ),
                )}
              </tr>
            </thead>
            <tbody>
              {records.map((item) => {
                const assigned = assignmentFor(registry, item.id);
                return (
                  <tr key={item.id}>
                    <td>
                      <button
                        className="wj-r-table-driver"
                        type="button"
                        onClick={() => setSelectedRoute(item.id)}
                      >
                        {item.origin} → {item.destination}
                      </button>
                      <small>{item.reference}</small>
                    </td>
                    <td>
                      {assigned.truck?.name}
                      <small>{assigned.truck?.detail}</small>
                    </td>
                    <td>
                      {assigned.cargo?.name}
                      <small>
                        {assigned.cargo?.code} · {assigned.cargo?.kg} kg
                      </small>
                    </td>
                    <td>{date(departureFor(workspaceId, item.id))}</td>
                    <td>{date(completed.get(item.id))}</td>
                    <td>{number.format(item.road.distanceKm)} km</td>
                    <td>
                      <span className="wj-e-status" data-status={item.status}>
                        {statusLabel(item, language)}
                      </span>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}

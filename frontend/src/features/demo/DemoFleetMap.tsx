import { lazy, Suspense, useContext, useState } from 'react';
import type { ReactNode } from 'react';
import type { Language } from '../institutional/content';
import { FleetSimulationContext } from './fleetSimulationContext';
import { fleetCopy } from './fleetCopy';
import { enterpriseLocale } from './enterpriseLocale';
import { EnterpriseIcon } from './EnterpriseIcon';
import type { FleetVehicle } from './fleetSimulationContext';
import type { SimulationSpeed } from './demoFleetState';
import './demo-road-map.css';

const RoadMap = lazy(() => import('./RoadMapView'));

export function DemoFleetMap({
  language,
  selectedId,
  fallback,
  onSelect,
  onOverview,
  expanded = false,
  onToggleFocus,
  onInspect,
}: {
  language: Language;
  selectedId?: string;
  fallback: ReactNode;
  onSelect?: (id: string) => void;
  onOverview?: () => void;
  expanded?: boolean;
  onToggleFocus?: () => void;
  onInspect?: (id: string) => void;
}) {
  const fleet = useContext(FleetSimulationContext);
  const [confirm, setConfirm] = useState(false);
  const [routeFilter, setRouteFilter] = useState<FleetVehicle['status'] | 'ALL'>('ALL');
  const text = fleetCopy[language];
  if (!fleet) return <>{fallback}</>;

  if (!fleet.ready) {
    return (
      <div className="wj-road-loading" role={fleet.error ? 'alert' : 'status'}>
        <p>{fleet.error ? text.error : text.loading}</p>
        {fleet.error && (
          <button type="button" onClick={fleet.retry}>
            {text.retry}
          </button>
        )}
      </div>
    );
  }

  const selectedVehicles = selectedId
    ? fleet.vehicles.filter(({ id }) => id === selectedId)
    : fleet.vehicles;
  const matching = selectedVehicles.filter(
    (item) => routeFilter === 'ALL' || item.status === routeFilter,
  );
  const activeFilter = selectedId ? 'ALL' : routeFilter;
  const visible = activeFilter === 'ALL' ? selectedVehicles : matching;
  if (!selectedVehicles.length) return <>{fallback}</>;
  const vehicle = selectedId ? visible[0] : undefined;
  const locale = enterpriseLocale(language);
  const number = new Intl.NumberFormat(locale, { maximumFractionDigits: 0 });
  const remaining = vehicle ? Math.ceil(vehicle.road.distanceKm * (1 - vehicle.progress)) : 0;
  const minutes = Math.ceil((remaining * 60) / 80);
  const activeCount = fleet.vehicles.filter((item) => item.status === 'IN_TRANSIT').length;
  const totalDistance = fleet.vehicles.reduce(
    (sum, item) => sum + item.road.distanceKm * item.progress,
    0,
  );

  return (
    <section className="wj-road-panel" aria-label={selectedId ? text.selected : text.title}>
      <div className="wj-fleet-head">
        <div>
          {vehicle ? (
            <>
              <button
                type="button"
                className="wj-fleet-back"
                onClick={onOverview ?? fleet.overview}
              >
                ← {text.overview}
              </button>
              <h4>
                {vehicle.origin} → {vehicle.destination}
              </h4>
              <small>
                {vehicle.reference} · {text.status[vehicle.status]}
              </small>
            </>
          ) : (
            <>
              <h4>{text.title}</h4>
              <small className="wj-e-map-state">
                <i data-moving={!fleet.paused && activeCount > 0} />
                {fleet.paused ? text.paused : activeCount + ' · ' + text.moving}
              </small>
            </>
          )}
        </div>
        {!vehicle && (
          <div className="wj-fleet-head-actions">
            <div className="wj-fleet-distance">
              <strong>{number.format(totalDistance)} km</strong>
              <small>{text.travelled}</small>
            </div>
            {onToggleFocus && (
              <button
                type="button"
                className="wj-e-map-focus"
                aria-pressed={expanded}
                aria-label={expanded ? text.restoreMap : text.expandMap}
                title={expanded ? text.restoreMap : text.expandMap}
                onClick={onToggleFocus}
              >
                <EnterpriseIcon name={expanded ? 'shrink' : 'expand'} />
              </button>
            )}
          </div>
        )}
        {vehicle?.status === 'PLANNED' && (
          <button
            type="button"
            className="wj-fleet-dispatch"
            onClick={() => fleet.dispatch(vehicle.id)}
          >
            {text.dispatch}
          </button>
        )}
      </div>

      <div className="wj-road-toolbar">
        {vehicle ? (
          <div className="wj-road-legend">
            <span>
              <i className={'wj-road-legend-' + vehicle.status.toLowerCase()} />
              {text.status[vehicle.status]}
            </span>
          </div>
        ) : (
          <div
            className="wj-road-legend wj-e-route-filters"
            role="group"
            aria-label={text.filterRoutes}
          >
            <button
              type="button"
              aria-pressed={activeFilter === 'ALL'}
              onClick={() => setRouteFilter('ALL')}
            >
              {text.allRoutes}
            </button>
            {(['PLANNED', 'IN_TRANSIT', 'DELIVERED'] as const).map((status) => {
              const count = fleet.vehicles.filter((item) => item.status === status).length;
              return (
                <button
                  key={status}
                  type="button"
                  disabled={!count && activeFilter !== status}
                  aria-pressed={activeFilter === status}
                  onClick={() =>
                    setRouteFilter((previous) => (previous === status ? 'ALL' : status))
                  }
                >
                  <i className={'wj-road-legend-' + status.toLowerCase()} />
                  {text.status[status]} <span>{count}</span>
                </button>
              );
            })}
          </div>
        )}
        <div className="wj-fleet-controls">
          <label className="wj-fleet-speed">
            <span>{text.speed}</span>
            <select
              value={fleet.speed}
              onChange={(event) =>
                fleet.setSpeed(Number(event.currentTarget.value) as SimulationSpeed)
              }
            >
              {[0.5, 1, 2, 4].map((speed) => (
                <option key={speed} value={speed}>
                  {speed}×
                </option>
              ))}
            </select>
          </label>
          <button
            type="button"
            disabled={!activeCount}
            onClick={() => fleet.setPaused(!fleet.paused)}
          >
            {fleet.paused ? '▶ ' + text.play : 'Ⅱ ' + text.pause}
          </button>
          <button
            type="button"
            className="wj-fleet-reset"
            onClick={() => setConfirm(!confirm)}
            aria-expanded={confirm}
          >
            ↻ {text.restart}
          </button>
        </div>
      </div>

      {confirm && (
        <div className="wj-fleet-confirm">
          <p>{text.confirm}</p>
          <div>
            <button type="button" onClick={() => setConfirm(false)}>
              {text.cancel}
            </button>
            <button
              type="button"
              onClick={() => {
                setConfirm(false);
                fleet.restart();
              }}
            >
              {text.confirmRestart}
            </button>
          </div>
        </div>
      )}

      <Suspense
        fallback={
          <div className="wj-road-loading" role="status">
            {text.loading}
          </div>
        }
      >
        <RoadMap
          vehicles={visible}
          language={language}
          selected={Boolean(selectedId)}
          {...(onInspect ? { onInspect } : {})}
          onSelect={onSelect ?? (selectedId ? () => undefined : fleet.select)}
        />
      </Suspense>

      {!visible.length && (
        <p className="wj-e-map-empty" role="status">
          {text.noMatchingRoutes}
        </p>
      )}

      {vehicle && (
        <dl className="wj-road-telemetry">
          <div>
            <dt>{text.progress}</dt>
            <dd>{number.format(vehicle.progress * 100)}%</dd>
            <progress max={1} value={vehicle.progress} aria-label={text.progress} />
          </div>
          <div>
            <dt>{text.velocity}</dt>
            <dd>
              {vehicle.status === 'IN_TRANSIT' && !fleet.paused ? '80' : '0'} <small>km/h</small>
            </dd>
          </div>
          <div>
            <dt>{text.travelled}</dt>
            <dd>
              {number.format(vehicle.road.distanceKm * vehicle.progress)}{' '}
              <small>/ {number.format(vehicle.road.distanceKm)} km</small>
            </dd>
          </div>
          <div>
            <dt>{text.eta}</dt>
            <dd>
              {Math.floor(minutes / 60)} h {minutes % 60} min
            </dd>
            <small>{number.format(remaining)} km</small>
          </div>
        </dl>
      )}

      <p className="wj-road-note">
        {text.note} · <a href="https://routing.openstreetmap.de/about.html">OSRM / FOSSGIS</a>
      </p>
    </section>
  );
}

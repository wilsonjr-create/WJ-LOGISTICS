import { useEffect, useRef, useState } from 'react';
import type { Language } from '../institutional/content';
import type { FleetVehicle } from './fleetSimulationContext';
import { enterpriseCopy } from './enterpriseCopy';
import { enterpriseLocale } from './enterpriseLocale';
import { fleetMetrics } from './enterpriseMetrics';
import { appendNetworkSample, networkSeries } from './networkTelemetry';
import type { NetworkSample } from './networkTelemetry';

type ChartProps = {
  vehicles: FleetVehicle[];
  language: Language;
  select: (id: string) => void;
};

function DistanceComparison({ vehicles, language, select }: ChartProps) {
  const text = enterpriseCopy[language];
  const number = new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 });
  const maximum = Math.max(
    100,
    Math.ceil(Math.max(0, ...vehicles.map((v) => v.road.distanceKm)) / 100) * 100,
  );
  const byDistance = [...vehicles].sort(
    (a, b) => b.road.distanceKm - a.road.distanceKm || a.destination.localeCompare(b.destination),
  );
  const formatKm = (km: number) => number.format(km) + ' km';
  return (
    <section
      className="wj-e-panel wj-e-v6-chart wj-e-distance-comparison"
      aria-label={text.distanceComparison}
    >
      <div className="wj-e-v6-chart-head">
        <h2>{text.distanceComparison}</h2>
        <div className="wj-e-v6-legend">
          <span>
            <i data-kind="covered" />
            {text.covered}
          </span>
          <span>
            <i data-kind="delivered" />
            {text.delivered}
          </span>
          <span>
            <i data-kind="remaining" />
            {text.distanceLeft}
          </span>
        </div>
      </div>
      {!byDistance.length ? (
        <p className="wj-e-empty">{text.noRows}</p>
      ) : (
        <div className="wj-e-v6-column-chart">
          <div className="wj-e-v6-y-axis" aria-hidden="true">
            {[maximum, maximum * 0.75, maximum / 2, maximum * 0.25, 0].map((value) => (
              <span key={value}>{formatKm(value)}</span>
            ))}
          </div>
          <div
            className="wj-e-v6-columns"
            style={{ gridTemplateColumns: 'repeat(' + byDistance.length + ', minmax(0, 1fr))' }}
          >
            <div className="wj-e-v6-column-grid" aria-hidden="true">
              <i />
              <i />
              <i />
              <i />
              <i />
            </div>
            {byDistance.map((vehicle) => {
              const distance = vehicle.road.distanceKm;
              const covered = Math.min(distance, Math.max(0, vehicle.progress * distance));
              return (
                <button
                  className="wj-e-v6-column"
                  type="button"
                  key={vehicle.id}
                  data-status={vehicle.status}
                  aria-label={
                    vehicle.destination +
                    ' · ' +
                    text.covered +
                    ': ' +
                    formatKm(covered) +
                    ' · ' +
                    text.distanceLeft +
                    ': ' +
                    formatKm(distance - covered)
                  }
                  title={
                    vehicle.destination + ' · ' + formatKm(covered) + ' / ' + formatKm(distance)
                  }
                  onClick={() => select(vehicle.id)}
                >
                  <span className="wj-e-v6-column-plot" aria-hidden="true">
                    <span
                      className="wj-e-v6-column-bar"
                      style={{ height: (distance / maximum) * 100 + '%' }}
                    >
                      <span className="wj-e-v6-column-total">{number.format(distance)}</span>
                      <i
                        style={{ height: (distance > 0 ? (covered / distance) * 100 : 0) + '%' }}
                      />
                    </span>
                  </span>
                  <span className="wj-e-v6-column-city">{vehicle.destination}</span>
                  <small>
                    {number.format(covered)} / {number.format(distance)} km
                  </small>
                </button>
              );
            })}
          </div>
        </div>
      )}
    </section>
  );
}

function NetworkMovement({ vehicles, language }: Omit<ChartProps, 'select'>) {
  const text = enterpriseCopy[language];
  const traveled = fleetMetrics(vehicles).traveledKm;
  const latest = useRef(traveled);
  const [samples, setSamples] = useState<NetworkSample[]>(() => [{ at: Date.now(), km: traveled }]);
  useEffect(() => {
    latest.current = traveled;
  }, [traveled]);
  useEffect(() => {
    const interval = window.setInterval(() => {
      const sample = { at: Date.now(), km: latest.current };
      setSamples((previous) => appendNetworkSample(previous, sample));
    }, 2_000);
    return () => window.clearInterval(interval);
  }, []);

  const series = networkSeries(samples);
  const number = new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 });
  const max = Math.max(10, Math.ceil(series.gain / 10) * 10);
  const width = 340,
    height = 108;
  const x = (seconds: number) => (series.elapsed > 0 ? (seconds / series.elapsed) * width : width);
  const y = (km: number) => height - (km / max) * height;
  const points = series.points.map((point) => [x(point.seconds), y(point.km)]);
  const line = points.map(([px, py], index) => (index === 0 ? 'M' : 'L') + px + ' ' + py).join(' ');
  const first = points[0];
  const last = points.at(-1);
  const area =
    first && last
      ? line + ' L' + last[0] + ' ' + height + ' L' + first[0] + ' ' + height + ' Z'
      : '';

  return (
    <section
      className="wj-e-panel wj-e-v6-chart wj-e-v6-movement"
      aria-label={text.networkMovement}
    >
      <div className="wj-e-v6-chart-head">
        <h2>{text.networkMovement}</h2>
        <span className="wj-e-v6-window">{text.observationWindow}</span>
      </div>
      <div className="wj-e-v6-movement-heading">
        <strong>
          {number.format(series.gain)} <small>km</small>
        </strong>
        <span>{text.distanceAdded}</span>
      </div>
      <div
        className="wj-e-v6-line-chart"
        role="img"
        aria-label={
          number.format(series.gain) +
          ' km · ' +
          text.distanceAdded +
          ' · ' +
          Math.round(series.elapsed) +
          ' s'
        }
      >
        <div className="wj-e-v6-line-axis" aria-hidden="true">
          <span>{number.format(max)}</span>
          <span>{number.format(max * 0.75)}</span>
          <span>{number.format(max / 2)}</span>
          <span>{number.format(max * 0.25)}</span>
          <span>0</span>
        </div>
        <svg
          viewBox={'-5 -5 ' + (width + 10) + ' ' + (height + 10)}
          preserveAspectRatio="none"
          aria-hidden="true"
        >
          {[0, height / 4, height / 2, height * 0.75, height].map((value) => (
            <line
              key={value}
              className="wj-e-v6-gridline"
              x1={0}
              x2={width}
              y1={value}
              y2={value}
              vectorEffect="non-scaling-stroke"
            />
          ))}
          <path className="wj-e-v6-area" d={area} />
          <path className="wj-e-v6-line" d={line} vectorEffect="non-scaling-stroke" />
          {last && (
            <circle
              className="wj-e-v6-point"
              cx={last[0]}
              cy={last[1]}
              r={3.5}
              vectorEffect="non-scaling-stroke"
            />
          )}
        </svg>
      </div>
      <div className="wj-e-v6-line-labels" aria-hidden="true">
        <span>{series.elapsed > 0 ? '−' + Math.round(series.elapsed) + ' s' : '0 s'}</span>
        <span>{text.now}</span>
      </div>
      <p className="wj-e-v6-chart-note">
        {samples.length < 2 ? text.measuring : text.observedOnly}
      </p>
    </section>
  );
}

export function EnterpriseDistanceCharts(props: ChartProps) {
  return (
    <div className="wj-e-v6-chart-grid">
      <DistanceComparison {...props} />
      <NetworkMovement
        key={props.vehicles.map((vehicle) => vehicle.id).join(':')}
        vehicles={props.vehicles}
        language={props.language}
      />
    </div>
  );
}

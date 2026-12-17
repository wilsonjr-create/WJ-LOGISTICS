import { useEffect, useState } from 'react';
import type { Language } from '../institutional/content';
import type { FleetVehicle } from './fleetSimulationContext';
import type { DemoRegistry } from './demoRegistry';
import { assignmentFor } from './demoRegistry';
import { EnterpriseMedia } from './EnterpriseMedia';
import { EnterpriseIcon } from './EnterpriseIcon';
import { enterpriseCopy } from './enterpriseCopy';
import { enterpriseLocale, madridTimeZone } from './enterpriseLocale';
import { estimatedMinutes } from './enterpriseMetrics';
import { conditionFor } from './spainWeather';
import { routeCities, routeLocation } from './enterpriseV8';
import { driverAlerts, recordDriverAlert } from './operationalLog';
import type { AlertKind, DriverAlert } from './operationalLog';
import { v8Copy } from './enterpriseV8Copy';

async function weatherNotice(city: string, language: Language, signal: AbortSignal) {
  const position = routeCities[city];
  if (!position) throw new Error('Unknown waypoint');
  const params = new URLSearchParams({
    latitude: String(position[0]),
    longitude: String(position[1]),
    current: 'temperature_2m,weather_code,is_day',
    temperature_unit: 'celsius',
    timezone: 'UTC',
  });
  const result = await fetch('https://api.open-meteo.com/v1/forecast?' + params, {
    credentials: 'omit',
    referrerPolicy: 'no-referrer',
    signal,
  });
  if (!result.ok) throw new Error('Weather unavailable');
  const data = (await result.json()) as {
    current?: {
      temperature_2m?: unknown;
      weather_code?: unknown;
      time?: unknown;
      is_day?: unknown;
    };
    current_units?: { temperature_2m?: unknown };
  };
  const { current } = data;
  if (
    !current ||
    data.current_units?.temperature_2m !== '°C' ||
    typeof current.temperature_2m !== 'number' ||
    !Number.isFinite(current.temperature_2m) ||
    typeof current.weather_code !== 'number' ||
    !Number.isInteger(current.weather_code) ||
    typeof current.time !== 'string' ||
    !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?$/.test(current.time) ||
    !Number.isFinite(Date.parse(current.time + 'Z')) ||
    Math.abs(Date.now() - Date.parse(current.time + 'Z')) > 90 * 60_000 ||
    (current.is_day !== 0 && current.is_day !== 1)
  )
    throw new Error('No current reading');
  const condition = conditionFor(current.weather_code, current.is_day === 1);
  const labels = {
    pt: {
      sun: 'Céu limpo',
      moon: 'Noite limpa',
      partly: 'Parcialmente nublado',
      cloud: 'Nublado',
      fog: 'Neblina',
      rain: 'Chuva',
      snow: 'Neve',
      storm: 'Tempestade',
      unknown: 'Desconhecido',
    },
    en: {
      sun: 'Clear',
      moon: 'Clear night',
      partly: 'Partly cloudy',
      cloud: 'Cloudy',
      fog: 'Fog',
      rain: 'Rain',
      snow: 'Snow',
      storm: 'Thunderstorm',
      unknown: 'Unknown',
    },
    es: {
      sun: 'Despejado',
      moon: 'Noche despejada',
      partly: 'Parcialmente nublado',
      cloud: 'Nublado',
      fog: 'Niebla',
      rain: 'Lluvia',
      snow: 'Nieve',
      storm: 'Tormenta',
      unknown: 'Desconocido',
    },
  } as const;
  return `${city}: ${Math.round(current.temperature_2m)}°C · ${labels[language][condition]} · ${v8Copy[language].weatherSource}`;
}
export function DriverTrackingCard({
  vehicle,
  registry,
  language,
  workspaceId,
  paused,
  close,
  openDriver,
}: {
  vehicle: FleetVehicle;
  registry: DemoRegistry;
  language: Language;
  workspaceId: string | undefined;
  paused: boolean;
  close: () => void;
  openDriver: (id: string) => void;
}) {
  const t = v8Copy[language];
  const e = enterpriseCopy[language];
  const { driver, truck } = assignmentFor(registry, vehicle.id);
  const { point, at, from, next } = routeLocation(vehicle);
  const [alerts, setAlerts] = useState<DriverAlert[]>(() => driverAlerts(workspaceId, vehicle.id));
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [request, setRequest] = useState<AbortController>();
  useEffect(() => () => request?.abort(), [request]);
  const minutes = estimatedMinutes(vehicle);
  const eta = minutes === null ? '—' : Math.floor(minutes / 60) + ' h ' + (minutes % 60) + ' min';
  const moving = vehicle.status === 'IN_TRANSIT' && !paused;
  const formatClock = (date: string) =>
    new Intl.DateTimeFormat(enterpriseLocale(language), {
      timeZone: madridTimeZone,
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(date));

  async function send(kind: AlertKind) {
    if (!workspaceId || vehicle.status !== 'IN_TRANSIT' || !driver) return;
    let detail: string = kind === 'speed' ? t.speedDetail : t.stopDetail;
    if (kind === 'weather') {
      if (!next || busy) return;
      const controller = new AbortController();
      setRequest(controller);
      setBusy(true);
      try {
        detail = await weatherNotice(
          next,
          language,
          AbortSignal.any([controller.signal, AbortSignal.timeout(12000)]),
        );
      } catch {
        if (!controller.signal.aborted) setNotice(t.noWeather);
        return;
      } finally {
        if (!controller.signal.aborted) setBusy(false);
      }
      if (controller.signal.aborted) return;
    }
    setAlerts(
      recordDriverAlert(workspaceId, vehicle.id, { kind, at: new Date().toISOString(), detail }),
    );
    setNotice(t.sent);
  }
  const enabled = Boolean(workspaceId && driver && vehicle.status === 'IN_TRANSIT');
  return (
    <section className="wj-v8-tracking-card wj-e-panel" aria-label={t.profile}>
      <header>
        <EnterpriseMedia record={driver} kind="driver" language={language} large />
        <div>
          <h2>{driver?.name ?? t.noDriver}</h2>
          <small>{driver?.code}</small>
          <span className="wj-e-status" data-status={vehicle.status}>
            {vehicle.status === 'IN_TRANSIT'
              ? e.transit
              : vehicle.status === 'PLANNED'
                ? e.planned
                : e.delivered}
          </span>
        </div>
        <button type="button" aria-label={t.close} className="wj-v8-close" onClick={close}>
          ×
        </button>
      </header>
      <div className="wj-v8-truck-line">
        <EnterpriseMedia record={truck} kind="truck" language={language} />
        <div>
          <strong>{truck?.name ?? '—'}</strong>
          <small>{truck?.code}</small>
          <small>
            {vehicle.origin} → {vehicle.destination}
          </small>
        </div>
      </div>
      <dl className="wj-v8-card-stats">
        <div>
          <dt>{t.speed}</dt>
          <dd>{moving ? '80' : '0'} km/h</dd>
        </div>
        <div>
          <dt>{e.progress}</dt>
          <dd>{Math.floor(vehicle.progress * 100)}%</dd>
        </div>
        <div>
          <dt>{e.eta}</dt>
          <dd>{eta}</dd>
        </div>
      </dl>
      <progress max={1} value={vehicle.progress} aria-label={e.progress} />
      <div className="wj-v8-location">
        <EnterpriseIcon name="tracking" />
        <div>
          <small>{t.location}</small>
          <strong>{at ?? `${t.between} ${from} ${t.and} ${next}`}</strong>
          <small>{point.map((value) => value.toFixed(4)).join(', ')}</small>
          {next && (
            <small>
              {t.nextCity}: {next}
            </small>
          )}
        </div>
      </div>
      <h3>{t.alert}</h3>
      <div className="wj-v8-alert-actions">
        {(['speed', 'stop', 'weather'] as const).map((kind) => (
          <button
            disabled={!enabled || (kind === 'weather' && (busy || !next))}
            type="button"
            key={kind}
            onClick={() => void send(kind)}
          >
            <EnterpriseIcon
              name={kind === 'weather' ? 'cloud' : kind === 'stop' ? 'calendar' : 'fleet'}
            />
            {kind === 'weather' && busy ? t.requesting : t[kind]}
          </button>
        ))}
      </div>
      {notice && <p role="status">{notice}</p>}
      {alerts.length > 0 && (
        <details open>
          <summary>
            {t.alertHistory} ({alerts.length})
          </summary>
          <ul>
            {alerts
              .slice(-3)
              .reverse()
              .map((alert, index) => (
                <li key={alert.at + index}>
                  <small>{formatClock(alert.at)}</small> {alert.detail}
                </li>
              ))}
          </ul>
        </details>
      )}
      {driver && (
        <button type="button" className="wj-r-profile-link" onClick={() => openDriver(driver.id)}>
          {t.profile} <EnterpriseIcon name="arrow" />
        </button>
      )}
    </section>
  );
}
